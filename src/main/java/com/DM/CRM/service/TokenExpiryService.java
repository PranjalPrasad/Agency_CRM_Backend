package com.DM.CRM.service;

/**
 * Step 19: ad-account logins that are about to expire or have expired. Called by TokenExpiryJob.
 * Safe to run twice: a token that was already marked is not marked or announced again.
 */
public interface TokenExpiryService {

    /** Marks tokens Expiring (within 7 days) or Expired, marks their ad accounts, and warns the agency team. Returns a summary. */
    String checkTokens();
}
