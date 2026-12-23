package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.ai.AiContext;
import com.DM.CRM.ai.AiContextBuilder;
import com.DM.CRM.ai.AiDemoAnswerBuilder;
import com.DM.CRM.ai.AiPromptBuilder;
import com.DM.CRM.dto.requestDto.AiAskRequest;
import com.DM.CRM.dto.responseDto.AiAnswerResponse;
import com.DM.CRM.dto.responseDto.AiStatusResponse;
import com.DM.CRM.entity.AiChatLog;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.AppException;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.provider.AiProvider;
import com.DM.CRM.repository.AiChatLogRepository;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AiService;
import com.DM.CRM.util.DateTimeUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Step 18: AI assistant.
 * Order of work: role check, daily limit, clean the question, read the numbers (with the caller's client scope),
 * answer, log. Deliberately NOT one big transaction: the slow call to the AI must not hold a database connection.
 * Demo mode (app.provider.ai=demo) never calls an AI: it answers with a summary of the numbers.
 * If the AI fails, the question is not counted against the daily limit.
 */
@Service
public class AiServiceImpl implements AiService {

    private static final Logger LOG = LoggerFactory.getLogger(AiServiceImpl.class);
    private static final Role[] CAN_USE = {Role.AGENCY_ADMIN, Role.EXECUTIVE};
    private static final int DAILY_LIMIT = 50;
    private static final int MAX_ANSWER = 4000;

    private final CurrentUserService currentUserService;
    private final AiContextBuilder contextBuilder;
    private final AiPromptBuilder promptBuilder;
    private final AiDemoAnswerBuilder demoAnswerBuilder;
    private final AiProvider aiProvider;
    private final AiChatLogRepository chatLogRepository;
    private final String mode;

    public AiServiceImpl(CurrentUserService currentUserService,
                         AiContextBuilder contextBuilder,
                         AiPromptBuilder promptBuilder,
                         AiDemoAnswerBuilder demoAnswerBuilder,
                         AiProvider aiProvider,
                         AiChatLogRepository chatLogRepository,
                         @Value("${app.provider.ai:demo}") String mode) {
        this.currentUserService = currentUserService;
        this.contextBuilder = contextBuilder;
        this.promptBuilder = promptBuilder;
        this.demoAnswerBuilder = demoAnswerBuilder;
        this.aiProvider = aiProvider;
        this.chatLogRepository = chatLogRepository;
        this.mode = mode.trim().toLowerCase();
    }

    @Override
    public AiAnswerResponse askAboutCampaigns(AiAskRequest request) {
        currentUserService.assertAnyRole(CAN_USE);
        Long userId = currentUserService.getUserId();

        long used = usedToday(userId);
        if (used >= DAILY_LIMIT) {
            throw new ConflictException("You have used all " + DAILY_LIMIT + " AI questions for today. Try again tomorrow");
        }
        String question = AiPromptBuilder.clean(request.question(), 500);
        if (question.isEmpty()) {
            throw new ValidationException("Type a question");
        }

        AiContext context = contextBuilder.build(request.clientId(), request.campaignId(), request.from(), request.to());
        String answer = isLive() ? askProvider(promptBuilder.build(context, question)) : demoAnswerBuilder.build(context);
        if (answer.length() > MAX_ANSWER) {
            answer = answer.substring(0, MAX_ANSWER);
        }

        AiChatLog log = new AiChatLog();
        log.setUserId(userId);
        log.setClientId(request.clientId());
        log.setCampaignId(request.campaignId());
        log.setQuestion(question);
        log.setAnswerLength(answer.length());
        log.setMode(isLive() ? mode : "demo");
        chatLogRepository.save(log);

        return new AiAnswerResponse(answer, isLive() ? mode : "demo", context.from(), context.to(),
                context.campaigns().size(), (int) Math.max(0, DAILY_LIMIT - used - 1), Instant.now());
    }

    @Override
    public AiStatusResponse status() {
        currentUserService.assertAnyRole(CAN_USE);
        long used = usedToday(currentUserService.getUserId());
        return new AiStatusResponse(isLive() ? mode : "demo", isLive(), DAILY_LIMIT, (int) used);
    }

    // ------------------------------------------------------------------ helpers

    private boolean isLive() {
        return !mode.equals("demo");
    }

    private long usedToday(Long userId) {
        Instant dayStart = DateTimeUtil.startOfDay(DateTimeUtil.today());
        return chatLogRepository.countByUserIdAndCreatedAtGreaterThanEqual(userId, dayStart);
    }

    /** AppException (for example "AI key is missing") goes to the user as it is. Anything else becomes a short, safe message. */
    private String askProvider(String prompt) {
        try {
            String answer = aiProvider.ask(prompt);
            return answer == null ? "" : answer.trim();
        } catch (AppException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            LOG.error("AI provider failed", ex);
            throw new ConflictException("The AI did not answer. Please try again in a moment");
        }
    }
}