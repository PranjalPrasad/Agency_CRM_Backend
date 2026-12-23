package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.AuditLogRequest;
import com.DM.CRM.dto.responseDto.AuditLogResponse;
import com.DM.CRM.dto.responseDto.AuditVerifyResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.entity.AuditLog;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.Role;
import com.DM.CRM.repository.AuditLogRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.AuthUser;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditLogService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.util.DateTimeUtil;
import com.DM.CRM.util.HashUtil;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Builds the SHA-256 chain. Hash of a row = SHA-256(previous hash + all fields of the row).
 * Changing or deleting any old row breaks every hash after it, and verify() finds the first broken row.
 * record() joins the caller's transaction, so if the business action fails, its audit row is rolled back too.
 */
@Service
@Transactional
public class AuditLogServiceImpl implements AuditService, AuditLogService {

    /** prev_hash of the very first row. */
    private static final String GENESIS = "0".repeat(64);
    private static final int MAX_TEXT = 1000;
    private static final int VERIFY_PAGE = 500;

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;

    public AuditLogServiceImpl(AuditLogRepository auditLogRepository,
                               UserRepository userRepository,
                               CurrentUserService currentUserService) {
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
    }

    @Override
    public void record(AuditCategory category, Long clientId, Long targetId, String text) {
        if (!com.DM.CRM.tenant.TenantContext.hasAgency()) {
            // no agency known (for example a failed login for an unknown email): there is no chain to append to
            return;
        }
        // no access check on purpose: any module (and the system itself) may write an audit row
        Long actorUserId = null;
        String actorName = "System";
        String actorRole = null;
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AuthUser actor) {
            actorUserId = actor.getUserId();
            actorRole = actor.getRole().getLabel();
            actorName = userRepository.findById(actor.getUserId())
                    .map(user -> user.getFullName())
                    .orElse(actor.getEmail());
        }

        String safeText = text == null ? "" : (text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) : text);
        String prevHash = auditLogRepository.findFirstByOrderByIdDesc().map(AuditLog::getHash).orElse(GENESIS);
        // MySQL keeps microseconds, so cut here: the hash must be the same after reading the row back
        Instant createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        String hash = computeHash(prevHash, category, clientId, targetId, actorUserId, actorName, actorRole, safeText, createdAt);

        auditLogRepository.save(new AuditLog(category, clientId, targetId, actorUserId, actorName, actorRole,
                safeText, prevHash, hash, createdAt));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> list(AuditLogRequest filter) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);

        Instant fromTime = filter.from() == null ? null : DateTimeUtil.startOfDay(filter.from());
        Instant toTime = filter.to() == null ? null : DateTimeUtil.startOfDay(filter.to().plusDays(1));
        Pageable pageable = PageRequest.of(Math.max(filter.page(), 0), Math.min(Math.max(filter.size(), 1), 100),
                Sort.by(Sort.Direction.DESC, "id"));
        Page<AuditLog> result = auditLogRepository.search(filter.category(), filter.userId(), filter.clientId(),
                fromTime, toTime, pageable);
        List<AuditLogResponse> content = result.getContent().stream().map(this::toResponse).toList();
        return PageResponse.of(content, result);
    }

    @Override
    @Transactional(readOnly = true)
    public AuditVerifyResponse verify() {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);

        String expectedPrev = GENESIS;
        long checked = 0;
        int pageNumber = 0;
        Page<AuditLog> page;
        do {
            page = auditLogRepository.findAll(PageRequest.of(pageNumber, VERIFY_PAGE, Sort.by(Sort.Direction.ASC, "id")));
            for (AuditLog row : page.getContent()) {
                String expectedHash = computeHash(row.getPrevHash(), row.getCategory(), row.getClientId(), row.getTargetId(),
                        row.getActorUserId(), row.getActorName(), row.getActorRole(), row.getText(), row.getCreatedAt());
                if (!row.getPrevHash().equals(expectedPrev) || !row.getHash().equals(expectedHash)) {
                    return new AuditVerifyResponse(false, checked, row.getId(),
                            "Audit chain is broken at entry " + row.getId() + ". An older entry was changed or removed.");
                }
                expectedPrev = row.getHash();
                checked++;
            }
            pageNumber++;
        } while (page.hasNext());

        return new AuditVerifyResponse(true, checked, null, "Audit chain is intact (" + checked + " entries checked).");
    }

    private AuditLogResponse toResponse(AuditLog row) {
        return new AuditLogResponse(row.getId(), row.getCategory(), row.getCategory().getLabel(), row.getClientId(),
                row.getTargetId(), row.getActorUserId(), row.getActorName(), row.getActorRole(), row.getText(),
                row.getPrevHash(), row.getHash(), row.getCreatedAt());
    }

    /** Every field is written as length:value so two different rows can never produce the same input text. */
    private static String computeHash(String prevHash, AuditCategory category, Long clientId, Long targetId,
                                      Long actorUserId, String actorName, String actorRole, String text, Instant createdAt) {
        StringBuilder input = new StringBuilder();
        append(input, prevHash);
        append(input, category.name());
        append(input, clientId == null ? "" : clientId.toString());
        append(input, targetId == null ? "" : targetId.toString());
        append(input, actorUserId == null ? "" : actorUserId.toString());
        append(input, actorName);
        append(input, actorRole == null ? "" : actorRole);
        append(input, text);
        append(input, createdAt.getEpochSecond() + "." + createdAt.getNano());
        return HashUtil.sha256Hex(input.toString());
    }

    private static void append(StringBuilder builder, String value) {
        builder.append(value.length()).append(':').append(value).append('|');
    }
}