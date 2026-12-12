package com.DM.CRM.service;

/**
 * Step 19: the morning summary email. Called by DailyDigestJob.
 * Owners and Managers get one email each. The numbers are the Dashboard numbers of THAT person, so a Manager only
 * reads about the clients assigned to them. Nothing to report = no email.
 */
public interface DailyDigestService {

    String sendDigests();
}
