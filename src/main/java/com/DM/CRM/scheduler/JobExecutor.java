package com.DM.CRM.scheduler;

import com.DM.CRM.entity.Agency;
import com.DM.CRM.service.AgencyService;
import com.DM.CRM.service.serviceImpl.AgencyServiceImpl;
import com.DM.CRM.tenant.TenantContext;
import java.time.Instant;
import java.time.ZonedDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Runs the body of a job the same way every time: claim the run, log start and end, save the result.
 * It never throws, so one broken job can never stop the scheduler thread or the other jobs.
 */
@Component
public class JobExecutor {

    private static final Logger LOG = LoggerFactory.getLogger(JobExecutor.class);

    private final JobRunGuard guard;
    private final AgencyService agencyService;

    public JobExecutor(JobRunGuard guard, AgencyService agencyService) {
        this.guard = guard;
        this.agencyService = agencyService;
    }

    /**
     * Runs the job once for every real agency (TRIAL or ACTIVE), each inside its own agency, with its own job_runs key
     * (runKey + "#a" + agencyId). One agency failing never stops the others.
     * When it is called while an agency is already set (an Owner pressing "run now"), it runs for that agency only.
     */
    public void executeForEachAgency(String jobName, String runKey, JobWork work) {
        Long own = TenantContext.agencyIdOrNull();
        if (own != null) {
            agencyService.runAs(own, () -> execute(jobName, runKey + "#a" + own, work));
            return;
        }
        for (Agency agency : agencyService.activeAgencies()) {
            Long id = agency.getId();
            try {
                agencyService.runAs(id, () -> execute(jobName, runKey + "#a" + id, work));
            } catch (RuntimeException ex) {
                LOG.error("Job {} could not start for agency {}", jobName, id, ex);
            }
        }
    }

    /**
     * For daily jobs. The scheduler calls this every hour; the job runs for the agencies whose LOCAL hour is localHour,
     * once per local date. Half-hour zones (India) therefore run at hh:30 local time.
     */
    public void executeDaily(String jobName, int localHour, JobWork work) {
        Instant now = Instant.now();
        for (Agency agency : agencyService.activeAgencies()) {
            ZonedDateTime local = now.atZone(AgencyServiceImpl.zoneOf(agency));
            if (local.getHour() != localHour) {
                continue;
            }
            Long id = agency.getId();
            String runKey = local.toLocalDate() + "#a" + id;
            try {
                agencyService.runAs(id, () -> execute(jobName, runKey, work));
            } catch (RuntimeException ex) {
                LOG.error("Job {} could not start for agency {}", jobName, id, ex);
            }
        }
    }

    public void execute(String jobName, String runKey, JobWork work) {
        boolean claimed;
        try {
            claimed = guard.tryStart(jobName, runKey);
        } catch (RuntimeException ex) {
            LOG.error("Job {} could not be started (job_runs not reachable)", jobName, ex);
            return;
        }
        if (!claimed) {
            LOG.info("Job {} [{}] already ran or is running. Skipped", jobName, runKey);
            return;
        }
        LOG.info("Job {} [{}] started", jobName, runKey);
        try {
            String summary = work.run();
            guard.finish(jobName, runKey, true, summary);
            LOG.info("Job {} [{}] finished: {}", jobName, runKey, summary);
        } catch (Exception ex) {
            LOG.error("Job {} [{}] failed", jobName, runKey, ex);
            try {
                guard.finish(jobName, runKey, false, ex.getClass().getSimpleName() + ": " + ex.getMessage());
            } catch (RuntimeException inner) {
                LOG.error("Job {} [{}]: the failure could not be saved", jobName, runKey, inner);
            }
        }
    }
}
