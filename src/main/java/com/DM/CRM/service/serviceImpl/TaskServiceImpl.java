package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.NotificationRequest;
import com.DM.CRM.dto.requestDto.TaskCommentRequest;
import com.DM.CRM.dto.requestDto.TaskRequest;
import com.DM.CRM.dto.requestDto.TaskStatusRequest;
import com.DM.CRM.dto.requestDto.TaskUpdateRequest;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.dto.responseDto.TaskDetailResponse;
import com.DM.CRM.dto.responseDto.TaskLogResponse;
import com.DM.CRM.dto.responseDto.TaskResponse;
import com.DM.CRM.dto.responseDto.TaskStatsResponse;
import com.DM.CRM.entity.Client;
import com.DM.CRM.entity.Creative;
import com.DM.CRM.entity.Task;
import com.DM.CRM.entity.TaskLog;
import com.DM.CRM.entity.User;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.enums.NotificationType;
import com.DM.CRM.enums.Role;
import com.DM.CRM.enums.TaskLogKind;
import com.DM.CRM.enums.TaskPriority;
import com.DM.CRM.enums.TaskRelatedType;
import com.DM.CRM.enums.TaskSource;
import com.DM.CRM.enums.TaskStatus;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.TaskMapper;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.CreativeRepository;
import com.DM.CRM.repository.TaskLogRepository;
import com.DM.CRM.repository.TaskRepository;
import com.DM.CRM.repository.UserClientAccessRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.NotificationService;
import com.DM.CRM.service.TaskService;
import com.DM.CRM.util.DateTimeUtil;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Step 10: tasks. Internal agency work, so every method is for staff roles only.
 * Rule order: role check, client access check, work, activity line, notification.
 * Every change leaves a line in task_logs (the "Comments and activity" list).
 * Price change tasks are created by PriceChangedTaskListener, not here.
 */
@Service
@Transactional
public class TaskServiceImpl implements TaskService {

    private static final Role[] STAFF = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.DESIGNER, Role.ACCOUNTANT};

    private final TaskRepository taskRepository;
    private final TaskLogRepository logRepository;
    private final ClientRepository clientRepository;
    private final UserRepository userRepository;
    private final UserClientAccessRepository userClientAccessRepository;
    private final CreativeRepository creativeRepository;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final TaskMapper taskMapper;
    private final NotificationService notificationService;

    public TaskServiceImpl(TaskRepository taskRepository,
                           TaskLogRepository logRepository,
                           ClientRepository clientRepository,
                           UserRepository userRepository,
                           UserClientAccessRepository userClientAccessRepository,
                           CreativeRepository creativeRepository,
                           CurrentUserService currentUserService,
                           ClientAccessService clientAccessService,
                           TaskMapper taskMapper,
                           NotificationService notificationService) {
        this.taskRepository = taskRepository;
        this.logRepository = logRepository;
        this.clientRepository = clientRepository;
        this.userRepository = userRepository;
        this.userClientAccessRepository = userClientAccessRepository;
        this.creativeRepository = creativeRepository;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.taskMapper = taskMapper;
        this.notificationService = notificationService;
    }

    // ------------------------------------------------------------------ reads

    @Override
    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> list(Long clientId, boolean mine, Long assigneeUserId, TaskStatus status,
                                           TaskPriority priority, TaskSource source, String due, String q, int page, int size) {
        currentUserService.assertAnyRole(STAFF);

        boolean allClients = false;
        Set<Long> ids = scope(clientId);
        if (ids == null) {
            allClients = true;
            ids = new HashSet<>();
            ids.add(-1L);
        }
        LocalDate today = DateTimeUtil.today();
        LocalDate dueFrom = null;
        LocalDate dueTo = null;
        boolean openOnly = false;
        String dueKey = due == null ? "" : due.trim().toLowerCase(Locale.ROOT);
        switch (dueKey) {
            case "" -> {
            }
            case "overdue" -> {
                dueTo = today.minusDays(1);
                openOnly = true;
            }
            case "today" -> {
                dueFrom = today;
                dueTo = today;
                openOnly = true;
            }
            case "week" -> {
                dueFrom = today.plusDays(1);
                dueTo = today.plusDays(7);
                openOnly = true;
            }
            case "later" -> {
                dueFrom = today.plusDays(8);
                openOnly = true;
            }
            default -> throw new ValidationException("due must be overdue, today, week or later");
        }
        Long assigneeId = mine ? currentUserService.getUserId() : assigneeUserId;
        // the query carries its own sort order, so the page request has no sort
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        Page<Task> result = taskRepository.search(allClients, ids, clientId, assigneeId, status, priority, source,
                dueFrom, dueTo, openOnly, blankToNull(q), pageable);
        return PageResponse.of(taskMapper.toResponses(result.getContent()), result);
    }

    @Override
    @Transactional(readOnly = true)
    public TaskStatsResponse stats(Long clientId) {
        currentUserService.assertAnyRole(STAFF);

        boolean allClients = false;
        Set<Long> ids = scope(clientId);
        if (ids == null) {
            allClients = true;
            ids = new HashSet<>();
            ids.add(-1L);
        }
        LocalDate today = DateTimeUtil.today();
        return new TaskStatsResponse(
                taskRepository.countFor(allClients, ids, null, null, null, true),
                taskRepository.countFor(allClients, ids, null, today, today, true),
                taskRepository.countFor(allClients, ids, null, null, today.minusDays(1), true),
                taskRepository.countFor(allClients, ids, TaskStatus.IN_REVIEW, null, null, false),
                taskRepository.countFor(allClients, ids, TaskStatus.DONE, null, null, false));
    }

    @Override
    @Transactional(readOnly = true)
    public TaskDetailResponse get(Long id) {
        currentUserService.assertAnyRole(STAFF);

        Task task = findTask(id);
        clientAccessService.assertCanAccess(task.getClientId());

        return new TaskDetailResponse(taskMapper.toResponse(task),
                taskMapper.toLogResponses(logRepository.findByTaskIdOrderByIdDesc(id)));
    }

    // ------------------------------------------------------------------ writes

    @Override
    public TaskResponse create(TaskRequest request) {
        currentUserService.assertAnyRole(STAFF);
        clientAccessService.assertCanAccess(request.clientId());

        Long clientId = request.clientId();
        checkClientExists(clientId);
        User assignee = checkAssignee(clientId, request.assigneeUserId());
        checkRelated(clientId, request.relatedType(), request.relatedId());

        TaskStatus status = request.status() == null ? TaskStatus.TO_DO : request.status();
        Task task = new Task();
        task.setClientId(clientId);
        task.setTitle(request.title().trim());
        task.setDescription(blankToNull(request.description()));
        task.setAssigneeUserId(assignee.getId());
        task.setPriority(request.priority());
        task.setDueDate(request.dueDate());
        task.setStatus(status);
        task.setSource(TaskSource.MANUAL);
        task.setRelatedType(request.relatedType());
        task.setRelatedId(request.relatedId());
        task.setCompletedAt(status == TaskStatus.DONE ? Instant.now() : null);
        Task saved = taskRepository.save(task);

        log(saved, TaskLogKind.ACTIVITY, "Created the task and assigned it to " + assignee.getFullName());
        notifyAssignee(saved, assignee.getId());
        return taskMapper.toResponse(saved);
    }

    @Override
    public TaskResponse update(Long id, TaskUpdateRequest request) {
        currentUserService.assertAnyRole(STAFF);

        Task task = findTask(id);
        clientAccessService.assertCanAccess(task.getClientId());

        User assignee = checkAssignee(task.getClientId(), request.assigneeUserId());
        checkRelated(task.getClientId(), request.relatedType(), request.relatedId());

        List<String> changes = new ArrayList<>();
        if (!Objects.equals(task.getAssigneeUserId(), assignee.getId())) {
            changes.add("Reassigned to " + assignee.getFullName());
        }
        if (!task.getDueDate().equals(request.dueDate())) {
            changes.add("Due date changed to " + request.dueDate());
        }
        if (task.getPriority() != request.priority()) {
            changes.add("Priority changed to " + request.priority().getLabel());
        }
        if (task.getStatus() != request.status()) {
            changes.add("Status changed to " + request.status().getLabel());
        }
        boolean reassigned = !Objects.equals(task.getAssigneeUserId(), assignee.getId());

        task.setTitle(request.title().trim());
        task.setDescription(blankToNull(request.description()));
        task.setAssigneeUserId(assignee.getId());
        task.setPriority(request.priority());
        task.setDueDate(request.dueDate());
        applyStatus(task, request.status());
        task.setRelatedType(request.relatedType());
        task.setRelatedId(request.relatedId());
        Task saved = taskRepository.save(task);

        if (changes.isEmpty()) {
            log(saved, TaskLogKind.ACTIVITY, "Details updated");
        }
        for (String change : changes) {
            log(saved, TaskLogKind.ACTIVITY, change);
        }
        if (reassigned) {
            notifyAssignee(saved, assignee.getId());
        }
        return taskMapper.toResponse(saved);
    }

    @Override
    public TaskResponse changeStatus(Long id, TaskStatusRequest request) {
        currentUserService.assertAnyRole(STAFF);

        Task task = findTask(id);
        clientAccessService.assertCanAccess(task.getClientId());

        TaskStatus from = task.getStatus();
        if (from == request.status()) {
            return taskMapper.toResponse(task);
        }
        applyStatus(task, request.status());
        Task saved = taskRepository.save(task);

        log(saved, TaskLogKind.ACTIVITY, "Moved from " + from.getLabel() + " to " + saved.getStatus().getLabel());
        return taskMapper.toResponse(saved);
    }

    @Override
    public TaskLogResponse addComment(Long id, TaskCommentRequest request) {
        currentUserService.assertAnyRole(STAFF);

        Task task = findTask(id);
        clientAccessService.assertCanAccess(task.getClientId());

        TaskLog saved = log(task, TaskLogKind.COMMENT, request.text().trim());
        Long me = currentUserService.getUserId();
        if (task.getAssigneeUserId() != null && !task.getAssigneeUserId().equals(me)) {
            notificationService.notifyUser(task.getAssigneeUserId(), task.getClientId(), new NotificationRequest(
                    NotificationType.TASK, "New comment on your task", cut(task.getTitle() + ": " + saved.getText(), 480),
                    task.getId(), "tasks.html?id=" + task.getId()));
        }
        return taskMapper.toLogResponses(List.of(saved)).get(0);
    }

    // ------------------------------------------------------------------ helpers

    /** null = the Owner, who may see every client. Otherwise the client ids the caller may open. */
    private Set<Long> scope(Long clientId) {
        if (clientId != null) {
            clientAccessService.assertCanAccess(clientId);
            Set<Long> one = new HashSet<>();
            one.add(clientId);
            return one;
        }
        if (clientAccessService.hasAllClientAccess()) {
            return null;
        }
        Set<Long> ids = new HashSet<>(clientAccessService.accessibleClientIds());
        if (ids.isEmpty()) {
            ids.add(-1L);
        }
        return ids;
    }

    private void applyStatus(Task task, TaskStatus status) {
        if (status == TaskStatus.DONE && task.getStatus() != TaskStatus.DONE) {
            task.setCompletedAt(Instant.now());
        } else if (status != TaskStatus.DONE) {
            task.setCompletedAt(null);
        }
        task.setStatus(status);
    }

    private TaskLog log(Task task, TaskLogKind kind, String text) {
        TaskLog line = new TaskLog();
        line.setClientId(task.getClientId());
        line.setTaskId(task.getId());
        line.setKind(kind);
        line.setText(cut(text, 1000));
        return logRepository.save(line);
    }

    private void notifyAssignee(Task task, Long assigneeId) {
        if (assigneeId.equals(currentUserService.getUserId())) {
            return;
        }
        notificationService.notifyUser(assigneeId, task.getClientId(), new NotificationRequest(NotificationType.TASK,
                "Task assigned to you", cut(task.getTitle(), 480), task.getId(), "tasks.html?id=" + task.getId()));
    }

    /** The assignee must be an active agency team member who works on this client (the Owner works on all). */
    private User checkAssignee(Long clientId, Long userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ValidationException("Assignee not found"));
        if (user.getStatus() != EntityStatus.ACTIVE || !user.getRole().isStaff()) {
            throw new ValidationException("The assignee must be an active agency team member");
        }
        if (user.getRole() != Role.AGENCY_ADMIN) {
            Client client = clientRepository.findById(clientId).orElseThrow(() -> new NotFoundException("Client not found"));
            boolean works = userClientAccessRepository.existsByUserIdAndClientId(userId, clientId)
                    || userId.equals(client.getManagerUserId());
            if (!works) {
                throw new ValidationException("The assignee is not assigned to this client");
            }
        }
        return user;
    }

    /** relatedType and relatedId go together. A creative must belong to the same client. */
    private void checkRelated(Long clientId, TaskRelatedType type, Long relatedId) {
        if (type == null && relatedId == null) {
            return;
        }
        if (type == null || relatedId == null) {
            throw new ValidationException("Send both relatedType and relatedId, or neither");
        }
        if (type == TaskRelatedType.CREATIVE) {
            Creative creative = creativeRepository.findById(relatedId)
                    .orElseThrow(() -> new ValidationException("Creative not found"));
            if (!creative.getClientId().equals(clientId)) {
                throw new ValidationException("Creative belongs to another client");
            }
        }
    }

    private void checkClientExists(Long clientId) {
        if (!clientRepository.existsById(clientId)) {
            throw new NotFoundException("Client not found");
        }
    }

    private Task findTask(Long id) {
        return taskRepository.findById(id).orElseThrow(() -> new NotFoundException("Task not found"));
    }

    private static String cut(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max - 3) + "...";
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}