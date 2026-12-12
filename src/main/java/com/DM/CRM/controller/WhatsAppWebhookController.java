package com.DM.CRM.controller;

import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.service.WhatsAppWebhookService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public (SecurityConfig permits /api/webhooks/**). No login: the verify token (GET) and the
 * X-Hub-Signature-256 header (POST) are checked first thing in WhatsAppWebhookService.
 */
@RestController
@RequestMapping("/api/webhooks/whatsapp")
public class WhatsAppWebhookController {

    private final WhatsAppWebhookService whatsAppWebhookService;

    public WhatsAppWebhookController(WhatsAppWebhookService whatsAppWebhookService) {
        this.whatsAppWebhookService = whatsAppWebhookService;
    }

    @GetMapping
    public ResponseEntity<String> verify(@RequestParam(name = "hub.mode", required = false) String mode,
                                         @RequestParam(name = "hub.verify_token", required = false) String verifyToken,
                                         @RequestParam(name = "hub.challenge", required = false) String challenge) {
        String answer = whatsAppWebhookService.verify(mode, verifyToken, challenge);
        return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(answer == null ? "" : answer);
    }

    @PostMapping
    public ApiResponse<Void> receive(@RequestBody String body,
                                     @RequestHeader(name = "X-Hub-Signature-256", required = false) String signature) {
        whatsAppWebhookService.receive(body, signature);
        return ApiResponse.success(null, "Received");
    }
}
