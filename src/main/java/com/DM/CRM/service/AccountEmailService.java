package com.DM.CRM.service;

import com.DM.CRM.entity.User;

/** Sends the two account emails: invite (set your password) and forgot-password (reset link). */
public interface AccountEmailService {

    /** Returns false when the email provider failed. The caller decides what to tell the person. */
    boolean sendInvite(User user, String rawToken);

    boolean sendPasswordReset(User user, String rawToken);
}
