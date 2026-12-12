package com.DM.CRM.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings under app.gemini (GEMINI_KEY, GEMINI_MODEL). Only used when app.provider.ai=gemini.
 * Empty or missing values fall back to safe defaults.
 */
@ConfigurationProperties(prefix = "app.gemini")
public record GeminiProperties(
        String apiKey,
        String model,
        String baseUrl,
        Integer timeoutSeconds,
        Integer maxOutputTokens,
        Double temperature) {

    public GeminiProperties {
        apiKey = apiKey == null ? "" : apiKey.trim();
        model = isBlank(model) ? "gemini-2.5-flash" : model.trim();
        baseUrl = isBlank(baseUrl) ? "https://generativelanguage.googleapis.com" : baseUrl.trim();
        timeoutSeconds = timeoutSeconds == null || timeoutSeconds < 1 ? 30 : timeoutSeconds;
        maxOutputTokens = maxOutputTokens == null || maxOutputTokens < 1 ? 1500 : maxOutputTokens;
        temperature = temperature == null ? 0.2 : temperature;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}