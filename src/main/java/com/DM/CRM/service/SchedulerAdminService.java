package com.DM.CRM.service;

import com.DM.CRM.dto.responseDto.JobRunResponse;

import java.util.List;

/**
 * Step 19: Owner-only view of the jobs, for testing and support.
 */
public interface SchedulerAdminService {

    /** Names of the jobs that are switched on. */
    List<String> jobs();

    /** Recent runs, newest first. jobName empty = all jobs. */
    List<JobRunResponse> runs(String jobName, int limit);

    /** Starts one job right now (it runs before this call returns) and returns its newest run. */
    JobRunResponse runNow(String jobName);
}
