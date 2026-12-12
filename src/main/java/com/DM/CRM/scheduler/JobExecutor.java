package com.DM.CRM.scheduler;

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

    public JobExecutor(JobRunGuard guard) {
        this.guard = guard;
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
