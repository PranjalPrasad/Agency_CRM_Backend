package com.DM.CRM.service;

/** WhatsApp Cloud API webhook (delivery status and replies). Public endpoint: the signature is the only door. */
public interface WhatsAppWebhookService {

    /** GET: Meta sends hub.mode, hub.verify_token and hub.challenge once when the URL is saved. Returns the challenge. */
    String verify(String mode, String verifyToken, String challenge);

    /** POST: checks X-Hub-Signature-256 over the raw body first, then writes one line to the integration log. */
    void receive(String rawBody, String signatureHeader);
}
