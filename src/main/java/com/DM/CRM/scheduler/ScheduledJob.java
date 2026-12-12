package com.DM.CRM.scheduler;

/**
 * A scheduled job. The @Scheduled method of the job calls run() with today's key.
 * Owner can also start a job by hand (POST /scheduler/jobs/{name}/run), with a key that is always new.
 */
public interface ScheduledJob {

    /** Short unique name, for example MetricsSyncJob. Used in job_runs and in the manual run URL. */
    String name();

    /** Runs the job unless the same runKey already ran. Never throws: a failure is saved as FAILED in job_runs. */
    void run(String runKey);
}
