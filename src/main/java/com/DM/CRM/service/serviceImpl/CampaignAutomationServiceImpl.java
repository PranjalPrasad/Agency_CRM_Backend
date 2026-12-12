package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.NotificationRequest;
import com.DM.CRM.entity.Campaign;
import com.DM.CRM.enums.CampaignStatus;
import com.DM.CRM.enums.NotificationType;
import com.DM.CRM.repository.CampaignRepository;
import com.DM.CRM.scheduler.JobRunGuard;
import com.DM.CRM.scheduler.SystemRunner;
import com.DM.CRM.service.CampaignAutomationService;
import com.DM.CRM.service.CampaignPublishService;
import com.DM.CRM.service.NotificationService;
import com.DM.CRM.util.DateTimeUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * Step 19: campaign status by date.
 * Not one big transaction: every campaign is its own call to CampaignPublishService (its own transaction), so one failing
 * campaign never undoes the others. The calls run as the built-in system Owner (see SystemRunner), so the golden rule,
 * the state machine and the Meta pause/resume all apply exactly as when a person clicks the button.
 * End dates first, then start dates. A campaign that cannot move gets ONE warning per day, not one per hour.
 */
@Service
public class CampaignAutomationServiceImpl implements CampaignAutomationService {

    private static final Logger LOG = LoggerFactory.getLogger(CampaignAutomationServiceImpl.class);
    private static final String WARN_KEY_PREFIX = "CampaignWarning";

    private final CampaignRepository campaignRepository;
    private final CampaignPublishService publishService;
    private final NotificationService notificationService;
    private final SystemRunner systemRunner;
    private final JobRunGuard guard;

    public CampaignAutomationServiceImpl(CampaignRepository campaignRepository,
                                         CampaignPublishService publishService,
                                         NotificationService notificationService,
                                         SystemRunner systemRunner,
                                         JobRunGuard guard) {
        this.campaignRepository = campaignRepository;
        this.publishService = publishService;
        this.notificationService = notificationService;
        this.systemRunner = systemRunner;
        this.guard = guard;
    }

    @Override
    public String run() {
        LocalDate today = DateTimeUtil.today();
        int completed = 0;
        int started = 0;
        int blocked = 0;

        List<Campaign> ended = campaignRepository.findByStatusInAndEndDateBefore(
                List.of(CampaignStatus.ACTIVE, CampaignStatus.PAUSED), today);
        for (Campaign campaign : ended) {
            try {
                systemRunner.runAsSystem(() -> publishService.complete(campaign.getId()));
                completed++;
            } catch (RuntimeException ex) {
                blocked++;
                warn(campaign, today, NotificationType.AD_FAIL, "Campaign could not be completed automatically",
                        campaign.getName() + " passed its end date but could not be stopped: " + ex.getMessage());
            }
        }

        List<Campaign> due = campaignRepository.findByStatusAndStartDateLessThanEqual(CampaignStatus.SCHEDULED, today);
        for (Campaign campaign : due) {
            try {
                systemRunner.runAsSystem(() -> publishService.publish(campaign.getId()));
                started++;
            } catch (RuntimeException ex) {
                blocked++;
                warn(campaign, today, NotificationType.GENERAL, "Scheduled campaign did not start",
                        campaign.getName() + " should start today but did not: " + ex.getMessage());
            }
        }
        return "Completed " + completed + ", started " + started + ", blocked " + blocked;
    }

    /** One warning per campaign per day (guard key), to the agency team of that client. */
    private void warn(Campaign campaign, LocalDate today, NotificationType type, String title, String message) {
        LOG.warn("Campaign {} did not move automatically: {}", campaign.getId(), message);
        if (!guard.claimOnce(WARN_KEY_PREFIX, campaign.getId() + "-" + today)) {
            return;
        }
        String text = message.length() <= 500 ? message : message.substring(0, 497) + "...";
        notificationService.notifyAgencyTeam(campaign.getClientId(), new NotificationRequest(type, title, text,
                campaign.getId(), "campaigns.html?id=" + campaign.getId()));
    }
}
