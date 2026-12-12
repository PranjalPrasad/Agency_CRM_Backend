package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.enums.IntegrationLogStatus;
import com.DM.CRM.enums.Platform;
import com.DM.CRM.exception.ForbiddenException;
import com.DM.CRM.service.IntegrationLogService;
import com.DM.CRM.service.WhatsAppWebhookService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Same safety rules as the Meta lead webhook: wrong token or wrong signature = 403 and an error line in the log.
 * Delivery receipts are only logged for now. Saving replies to the lead timeline is a later step.
 */
@Service
public class WhatsAppWebhookServiceImpl implements WhatsAppWebhookService {

    private final IntegrationLogService logService;
    private final String verifyToken;
    private final String appSecret;

    public WhatsAppWebhookServiceImpl(IntegrationLogService logService,
                                      @Value("${app.whatsapp.verify-token:}") String verifyToken,
                                      @Value("${app.whatsapp.app-secret:}") String appSecret) {
        this.logService = logService;
        this.verifyToken = verifyToken;
        this.appSecret = appSecret;
    }

    @Override
    public String verify(String mode, String token, String challenge) {
        boolean ok = "subscribe".equals(mode) && !verifyToken.isBlank() && token != null
                && MessageDigest.isEqual(verifyToken.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8));
        if (!ok) {
            logService.record(null, Platform.WHATSAPP, "Webhook verify failed", IntegrationLogStatus.ERROR, "Wrong verify token");
            throw new ForbiddenException("Webhook verification failed");
        }
        logService.record(null, Platform.WHATSAPP, "Webhook verified", IntegrationLogStatus.SUCCESS, "WhatsApp verified the webhook URL");
        return challenge;
    }

    @Override
    public void receive(String rawBody, String signatureHeader) {
        if (!signatureMatches(rawBody, signatureHeader)) {
            logService.record(null, Platform.WHATSAPP, "Webhook rejected", IntegrationLogStatus.ERROR, "Signature does not match");
            throw new ForbiddenException("Invalid signature");
        }
        logService.record(null, Platform.WHATSAPP, "Webhook received", IntegrationLogStatus.SUCCESS,
                "Message update received (" + (rawBody == null ? 0 : rawBody.length()) + " bytes)");
    }

    private boolean signatureMatches(String rawBody, String signatureHeader) {
        if (appSecret.isBlank() || rawBody == null || signatureHeader == null || !signatureHeader.startsWith("sha256=")) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(appSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal(rawBody.getBytes(StandardCharsets.UTF_8));
            byte[] received = HexFormat.of().parseHex(signatureHeader.substring("sha256=".length()));
            return MessageDigest.isEqual(expected, received);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            return false;
        }
    }
}
