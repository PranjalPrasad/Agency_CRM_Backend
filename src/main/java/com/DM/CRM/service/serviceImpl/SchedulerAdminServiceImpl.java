package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.responseDto.JobRunResponse;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.scheduler.JobRunGuard;
import com.DM.CRM.scheduler.ScheduledJob;
import com.DM.CRM.service.SchedulerAdminService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Step 19: Owner-only view of the scheduled jobs.
 * The job beans only exist when app.scheduler.enabled is true, so they are read through an ObjectProvider.
 * With the scheduler switched off the list is empty and a manual run answers "not found" instead of
 * stopping the whole application at start-up.
 */
@Service
public class SchedulerAdminServiceImpl implements SchedulerAdminService {

    private static final DateTimeFormatter KEY_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private final ObjectProvider<ScheduledJob> jobProvider;
    private final JobRunGuard jobRunGuard;

    public SchedulerAdminServiceImpl(ObjectProvider<ScheduledJob> jobProvider, JobRunGuard jobRunGuard) {
        this.jobProvider = jobProvider;
        this.jobRunGuard = jobRunGuard;
    }

    @Override
    public List<String> jobs() {
        return jobProvider.orderedStream()
                .map(ScheduledJob::name)
                .sorted()
                .toList();
    }

    @Override
    public List<JobRunResponse> runs(String jobName, int limit) {
        String filter = (jobName == null || jobName.isBlank()) ? null : jobName.trim();
        return jobRunGuard.recent(filter, limit);
    }

    @Override
    public JobRunResponse runNow(String jobName) {
        ScheduledJob job = jobProvider.orderedStream()
                .filter(j -> j.name().equalsIgnoreCase(jobName == null ? "" : jobName.trim()))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Job not found or scheduler is switched off: " + jobName));

        // A key that is always new, so the "run once per key" guard never skips a manual run.
        String runKey = "manual-" + LocalDateTime.now().format(KEY_FORMAT);
        job.run(runKey);

        List<JobRunResponse> latest = jobRunGuard.recent(job.name(), 1);
        if (latest.isEmpty()) {
            throw new NotFoundException("The job ran but no run was saved in job_runs: " + job.name());
        }
        return latest.get(0);
    }
}