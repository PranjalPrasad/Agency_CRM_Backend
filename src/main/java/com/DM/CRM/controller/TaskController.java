package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.TaskCommentRequest;
import com.DM.CRM.dto.requestDto.TaskRequest;
import com.DM.CRM.dto.requestDto.TaskStatusRequest;
import com.DM.CRM.dto.requestDto.TaskUpdateRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.dto.responseDto.TaskDetailResponse;
import com.DM.CRM.dto.responseDto.TaskLogResponse;
import com.DM.CRM.dto.responseDto.TaskResponse;
import com.DM.CRM.dto.responseDto.TaskStatsResponse;
import com.DM.CRM.enums.TaskPriority;
import com.DM.CRM.enums.TaskSource;
import com.DM.CRM.enums.TaskStatus;
import com.DM.CRM.service.TaskService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Step 10 endpoints: tasks. Agency staff only, client users get 403.
 * Controller only validates and calls one service method. All rules live in TaskService.
 */
@RestController
@RequestMapping("/api/tasks")
@PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER','ACCOUNTANT')")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @GetMapping
    public ApiResponse<PageResponse<TaskResponse>> list(@RequestParam(required = false) Long clientId,
                                                        @RequestParam(defaultValue = "false") boolean mine,
                                                        @RequestParam(required = false) Long assigneeUserId,
                                                        @RequestParam(required = false) TaskStatus status,
                                                        @RequestParam(required = false) TaskPriority priority,
                                                        @RequestParam(required = false) TaskSource source,
                                                        @RequestParam(required = false) String due,
                                                        @RequestParam(required = false) String q,
                                                        @RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(taskService.list(clientId, mine, assigneeUserId, status, priority, source, due, q, page, size));
    }

    @GetMapping("/stats")
    public ApiResponse<TaskStatsResponse> stats(@RequestParam(required = false) Long clientId) {
        return ApiResponse.success(taskService.stats(clientId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<TaskResponse> create(@Valid @RequestBody TaskRequest request) {
        return ApiResponse.success(taskService.create(request), "Task created");
    }

    @GetMapping("/{id}")
    public ApiResponse<TaskDetailResponse> get(@PathVariable Long id) {
        return ApiResponse.success(taskService.get(id));
    }

    @PutMapping("/{id}")
    public ApiResponse<TaskResponse> update(@PathVariable Long id, @Valid @RequestBody TaskUpdateRequest request) {
        return ApiResponse.success(taskService.update(id, request), "Task updated");
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<TaskResponse> changeStatus(@PathVariable Long id, @Valid @RequestBody TaskStatusRequest request) {
        return ApiResponse.success(taskService.changeStatus(id, request), "Task status changed");
    }

    @PostMapping("/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<TaskLogResponse> addComment(@PathVariable Long id, @Valid @RequestBody TaskCommentRequest request) {
        return ApiResponse.success(taskService.addComment(id, request), "Comment added");
    }
}