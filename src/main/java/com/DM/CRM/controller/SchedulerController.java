package com.DM.CRM.controller;

import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.JobRunResponse;
import com.DM.CRM.service.SchedulerAdminService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Step 19 endpoints (Owner only): see the jobs, see their runs, start one by hand for testing.
 * Controller only calls one service method.
 */
@RestController
@RequestMapping("/api/scheduler")
public class SchedulerController {

    private final SchedulerAdminService schedulerAdminService;

    public SchedulerController(SchedulerAdminService schedulerAdminService) {
        this.schedulerAdminService = schedulerAdminService;
    }

    @GetMapping("/jobs")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<List<String>> jobs() {
        return ApiResponse.success(schedulerAdminService.jobs());
    }

    @GetMapping("/runs")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<List<JobRunResponse>> runs(@RequestParam(required = false) String job,
                                                  @RequestParam(defaultValue = "30") int limit) {
        return ApiResponse.success(schedulerAdminService.runs(job, limit));
    }

    @PostMapping("/jobs/{name}/run")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<JobRunResponse> runNow(@PathVariable String name) {
        return ApiResponse.success(schedulerAdminService.runNow(name), "Job finished");
    }
}