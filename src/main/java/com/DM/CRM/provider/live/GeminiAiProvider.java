package com.DM.CRM.provider.live;

import com.DM.CRM.config.GeminiProperties;
import com.DM.CRM.exception.AppException;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotConfiguredException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.provider.AiProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Real Gemini (Google Generative Language API, generateContent).
 * The key stays on the server and is sent in a header (never in the URL). The prompt is never logged,
 * because it holds client numbers. ask() throws AppException with a short, safe message;
 * ping() throws only NotConfiguredException (that is the only type IntegrationService catches).
 */
@Component
@ConditionalOnProperty(name = "app.provider.ai", havingValue = "gemini")
public class GeminiAiProvider implements AiProvider {

    private static final Logger LOG = LoggerFactory.getLogger(GeminiAiProvider.class);
    private static final Pattern MODEL_NAME = Pattern.compile("[A-Za-z0-9._-]{1,80}");
    private static final String KEY_HEADER = "x-goog-api-key";

    private final GeminiProperties properties;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public GeminiAiProvider(GeminiProperties properties) {
        this.properties = properties;
    }

    @Override
    public String ask(String prompt) {
        checkSettings();
        if (prompt == null || prompt.isBlank()) {
            throw new ValidationException("Type a question");
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", prompt)))));
        body.put("generationConfig", Map.of(
                "temperature", properties.temperature(),
                "maxOutputTokens", properties.maxOutputTokens()));

        String json;
        try {
            json = jsonMapper.writeValueAsString(body);
        } catch (RuntimeException ex) {
            LOG.error("Could not build the Gemini request", ex);
            throw new ConflictException("The AI request could not be prepared. Please try again");
        }

        HttpRequest request = buildRequest(modelUrl(":generateContent"), properties.timeoutSeconds())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response = send(request, true);
        int status = response.statusCode();
        if (status / 100 != 2) {
            throw answerError(status, response.body());
        }
        return extractText(response.body());
    }

    /** Checks the key and the model name without spending a generation (GET model info). */
    @Override
    public void ping() {
        checkSettings();
        HttpRequest request = buildRequest(modelUrl(""), 10).GET().build();
        HttpResponse<String> response = send(request, false);
        int status = response.statusCode();
        if (status / 100 == 2) {
            return;
        }
        LOG.warn("Gemini ping answered HTTP {}: {}", status, errorMessage(response.body()));
        if (status == 400 || status == 401 || status == 403) {
            throw new NotConfiguredException("Gemini rejected the key. Check GEMINI_KEY");
        }
        if (status == 404) {
            throw new NotConfiguredException("Gemini model '" + properties.model() + "' was not found. Check GEMINI_MODEL");
        }
        throw new NotConfiguredException("Gemini is not reachable right now (HTTP " + status + ")");
    }

    // ------------------------------------------------------------------ helpers

    private void checkSettings() {
        if (properties.apiKey().isEmpty()) {
            throw new NotConfiguredException("Gemini key is missing (GEMINI_KEY)");
        }
        if (!MODEL_NAME.matcher(properties.model()).matches()) {
            throw new NotConfiguredException("GEMINI_MODEL has characters that are not allowed");
        }
        if (!properties.baseUrl().startsWith("https://")) {
            throw new NotConfiguredException("app.gemini.base-url must start with https://");
        }
    }

    private String modelUrl(String suffix) {
        String base = properties.baseUrl();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/v1beta/models/" + properties.model() + suffix;
    }

    private HttpRequest.Builder buildRequest(String url, int timeoutSeconds) {
        try {
            return HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header(KEY_HEADER, properties.apiKey());
        } catch (IllegalArgumentException ex) {
            throw new NotConfiguredException("Gemini settings are not valid (check GEMINI_KEY and app.gemini.base-url)");
        }
    }

    private HttpResponse<String> send(HttpRequest request, boolean forAnswer) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException ex) {
            LOG.warn("Gemini call failed: {}", ex.getClass().getSimpleName());
            throw failure(forAnswer, "The AI could not be reached. Please try again in a moment");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw failure(forAnswer, "The AI call was interrupted. Please try again");
        }
    }

    /** ask() reports a Conflict (try again); ping() reports NotConfigured (the settings screen shows it). */
    private static AppException failure(boolean forAnswer, String message) {
        return forAnswer ? new ConflictException(message) : new NotConfiguredException(message);
    }

    private AppException answerError(int status, String body) {
        LOG.warn("Gemini answered HTTP {}: {}", status, errorMessage(body));
        boolean badKey = status == 401 || status == 403
                || (status == 400 && body != null && body.contains("API_KEY_INVALID"));
        if (badKey) {
            return new NotConfiguredException("Gemini rejected the key. Check GEMINI_KEY");
        }
        if (status == 429) {
            return new ConflictException("The AI is busy right now. Please try again in a minute");
        }
        if (status >= 500) {
            return new ConflictException("The AI service has a problem right now. Please try again in a moment");
        }
        return new ConflictException("The AI did not accept this request. Please change the question and try again");
    }

    /** The error text from Google, cut short, for the server log only. It never holds the key. */
    private String errorMessage(String body) {
        if (body == null || body.isBlank()) {
            return "no details";
        }
        try {
            Map<?, ?> root = jsonMapper.readValue(body, Map.class);
            if (root.get("error") instanceof Map<?, ?> error && error.get("message") instanceof String message) {
                return message.length() > 200 ? message.substring(0, 200) : message;
            }
        } catch (RuntimeException ex) {
            // not JSON, fall through
        }
        return "no details";
    }

    private String extractText(String body) {
        Map<?, ?> root;
        try {
            root = jsonMapper.readValue(body, Map.class);
        } catch (RuntimeException ex) {
            LOG.warn("Gemini answer was not valid JSON");
            throw new ConflictException("The AI returned an answer that could not be read. Please try again");
        }

        List<?> candidates = root.get("candidates") instanceof List<?> list ? list : List.of();
        if (candidates.isEmpty()) {
            if (root.get("promptFeedback") instanceof Map<?, ?> feedback && feedback.get("blockReason") != null) {
                throw new ConflictException("The AI could not answer this question. Please rephrase it");
            }
            throw new ConflictException("The AI returned an empty answer. Please try again");
        }

        StringBuilder text = new StringBuilder();
        if (candidates.get(0) instanceof Map<?, ?> candidate
                && candidate.get("content") instanceof Map<?, ?> content
                && content.get("parts") instanceof List<?> parts) {
            for (Object item : parts) {
                if (item instanceof Map<?, ?> part
                        && part.get("text") instanceof String value
                        && !Boolean.TRUE.equals(part.get("thought"))) {
                    text.append(value);
                }
            }
        }
        String answer = text.toString().trim();
        if (answer.isEmpty()) {
            throw new ConflictException("The AI returned an empty answer. Please try again");
        }
        return answer;
    }
}