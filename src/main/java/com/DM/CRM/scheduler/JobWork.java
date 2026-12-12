package com.DM.CRM.scheduler;

/** The body of a job. Returns a short summary (counts) that is saved in job_runs. Any exception means the run FAILED. */
@FunctionalInterface
public interface JobWork {

    String run() throws Exception;
}
