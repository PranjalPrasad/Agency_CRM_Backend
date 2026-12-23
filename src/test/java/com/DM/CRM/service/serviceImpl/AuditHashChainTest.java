package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.responseDto.AuditVerifyResponse;
import com.DM.CRM.entity.AuditLog;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.Role;
import com.DM.CRM.repository.AuditLogRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.CurrentUserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The audit log is a chain: every row holds the hash of the row before it.
 * Changing or removing an old row must be found by verify(). The repository is a small in-memory list here.
 */
@ExtendWith(MockitoExtension.class)
class AuditHashChainTest {

    private static final String GENESIS = "0".repeat(64);

    @Mock
    private AuditLogRepository auditLogRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private CurrentUserService currentUserService;

    private final List<AuditLog> stored = new ArrayList<>();
    private AuditLogServiceImpl service;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        service = new AuditLogServiceImpl(auditLogRepository, userRepository, currentUserService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    /** Makes the mocked repository behave like a table: save adds a row, "last row" returns the newest. */
    private void useInMemoryTable() {
        when(auditLogRepository.findFirstByOrderByIdDesc())
                .thenAnswer(call -> stored.isEmpty() ? Optional.empty() : Optional.of(stored.get(stored.size() - 1)));
        when(auditLogRepository.save(any(AuditLog.class))).thenAnswer(call -> {
            AuditLog row = call.getArgument(0);
            stored.add(row);
            return row;
        });
    }

    private void recordThree() {
        useInMemoryTable();
        service.record(AuditCategory.PRICE_CHANGE, 1L, 10L, "Saree price 3999 to 4499");
        service.record(AuditCategory.APPROVAL, 1L, 11L, "Creative approved");
        service.record(AuditCategory.BILLING, 2L, 12L, "Invoice sent");
    }

    private AuditVerifyResponse runVerify() {
        when(auditLogRepository.findAll(any(Pageable.class))).thenAnswer(call -> new PageImpl<>(new ArrayList<>(stored)));
        return service.verify();
    }

    @Test
    void firstRowStartsFromGenesisAndEveryRowPointsToThePreviousHash() {
        recordThree();

        assertThat(stored).hasSize(3);
        assertThat(stored.get(0).getPrevHash()).isEqualTo(GENESIS);
        assertThat(stored.get(1).getPrevHash()).isEqualTo(stored.get(0).getHash());
        assertThat(stored.get(2).getPrevHash()).isEqualTo(stored.get(1).getHash());
        assertThat(stored.get(0).getHash()).hasSize(64).matches("[0-9a-f]{64}");
        assertThat(stored.get(0).getHash()).isNotEqualTo(stored.get(1).getHash());
    }

    @Test
    void anAuditRowWithNobodySignedInIsDoneBySystem() {
        useInMemoryTable();

        service.record(AuditCategory.SECURITY, null, null, "Failed login");

        assertThat(stored.get(0).getActorName()).isEqualTo("System");
        assertThat(stored.get(0).getActorUserId()).isNull();
    }

    @Test
    void anUntouchedChainIsValid() {
        recordThree();

        AuditVerifyResponse result = runVerify();

        assertThat(result.valid()).isTrue();
        assertThat(result.checked()).isEqualTo(3);
        verify(currentUserService).assertAnyRole(Role.AGENCY_ADMIN);
    }

    @Test
    void aChangedTextIsFound() {
        recordThree();
        AuditLog original = stored.get(1);
        stored.set(1, new AuditLog(original.getCategory(), original.getClientId(), original.getTargetId(),
                original.getActorUserId(), original.getActorName(), original.getActorRole(),
                "Creative approved (changed later)", original.getPrevHash(), original.getHash(), original.getCreatedAt()));

        AuditVerifyResponse result = runVerify();

        assertThat(result.valid()).isFalse();
        assertThat(result.checked()).isEqualTo(1);
        assertThat(result.message()).contains("broken");
    }

    @Test
    void aRemovedRowIsFound() {
        recordThree();
        stored.remove(1);

        AuditVerifyResponse result = runVerify();

        assertThat(result.valid()).isFalse();
        assertThat(result.message()).contains("broken");
    }

    @Test
    void anEmptyLogIsValid() {

        AuditVerifyResponse result = runVerify();

        assertThat(result.valid()).isTrue();
        assertThat(result.checked()).isZero();
    }
}