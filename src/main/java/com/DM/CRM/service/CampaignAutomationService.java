package com.DM.CRM.service;

/**
 * Step 19: moves campaigns by date. Called by CampaignStatusJob.
 * Uses CampaignPublishService, so every rule stays: only Approved creatives go live, and a running Meta campaign is
 * stopped on Meta when it completes. A campaign that cannot move gets ONE warning per day to the agency team.
 */
public interface CampaignAutomationService {

    /** Completes Active or Paused campaigns whose end date has passed, then starts Scheduled campaigns whose start date has come. */
    String run();
}
