package com.DM.CRM.listener;

import com.DM.CRM.dto.requestDto.NotificationRequest;
import com.DM.CRM.entity.ApprovalRecord;
import com.DM.CRM.entity.Creative;
import com.DM.CRM.enums.ApprovalAction;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.CreativeStatus;
import com.DM.CRM.enums.NotificationType;
import com.DM.CRM.event.CreativeOutdatedEvent;
import com.DM.CRM.event.PriceChangedEvent;
import com.DM.CRM.repository.ApprovalRecordRepository;
import com.DM.CRM.repository.CreativeRepository;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The golden rule: when a product price changes, every approved or waiting creative of that product becomes Outdated,
 * needs fresh approval, and the team is told. Nothing silently stays live with the old price.
 */
@ExtendWith(MockitoExtension.class)
class PriceChangedListenerTest {

    private static final Long CLIENT_ID = 10L;
    private static final Long PRODUCT_ID = 5L;

    @Mock
    private CreativeRepository creativeRepository;
    @Mock
    private ApprovalRecordRepository approvalRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private NotificationService notificationService;
    @Mock
    private AuditService auditService;

    @InjectMocks
    private PriceChangedListener listener;

    @Captor
    private ArgumentCaptor<Collection<CreativeStatus>> statusCaptor;
    @Captor
    private ArgumentCaptor<ApprovalRecord> approvalCaptor;
    @Captor
    private ArgumentCaptor<NotificationRequest> notificationCaptor;

    private static PriceChangedEvent event() {
        return new PriceChangedEvent(PRODUCT_ID, CLIENT_ID, "Kanjivaram Silk Saree",
                new BigDecimal("3999"), new BigDecimal("4499"), "Festival price update");
    }

    private static Creative creative(long id, CreativeStatus status) {
        Creative creative = new Creative();
        ReflectionTestUtils.setField(creative, "id", id);
        creative.setClientId(CLIENT_ID);
        creative.setProductId(PRODUCT_ID);
        creative.setTitle("Saree post " + id);
        creative.setCurrentVersion(2);
        creative.setStatus(status);
        ReflectionTestUtils.setField(creative, "submittedAt", Instant.now());
        return creative;
    }

    @Test
    void approvedAndWaitingCreativesBecomeOutdatedWithTheReason() {
        Creative approved = creative(1L, CreativeStatus.APPROVED);
        Creative waiting = creative(2L, CreativeStatus.WAITING_FOR_APPROVAL);
        when(creativeRepository.findByClientIdAndProductIdAndStatusIn(eq(CLIENT_ID), eq(PRODUCT_ID), any()))
                .thenReturn(List.of(approved, waiting));

        listener.onPriceChanged(event());

        for (Creative creative : List.of(approved, waiting)) {
            assertThat(creative.getStatus()).isEqualTo(CreativeStatus.OUTDATED);
            assertThat(creative.getOutdatedReason()).contains("3999").contains("4499").contains("Festival price update");
            assertThat(creative.getSubmittedAt()).isNull();
            assertThat(creative.getDecidedAt()).isNull();
        }
        verify(creativeRepository, times(2)).save(any(Creative.class));
    }

    @Test
    void onlyApprovedAndWaitingCreativesAreLookedFor() {
        when(creativeRepository.findByClientIdAndProductIdAndStatusIn(eq(CLIENT_ID), eq(PRODUCT_ID), any()))
                .thenReturn(List.of());

        listener.onPriceChanged(event());

        verify(creativeRepository).findByClientIdAndProductIdAndStatusIn(eq(CLIENT_ID), eq(PRODUCT_ID), statusCaptor.capture());
        assertThat(statusCaptor.getValue())
                .containsExactlyInAnyOrder(CreativeStatus.APPROVED, CreativeStatus.WAITING_FOR_APPROVAL)
                .doesNotContain(CreativeStatus.DRAFT, CreativeStatus.OUTDATED);
    }

    @Test
    void everyOutdatedCreativeGetsApprovalHistoryAuditAndAnEvent() {
        Creative first = creative(1L, CreativeStatus.APPROVED);
        Creative second = creative(2L, CreativeStatus.APPROVED);
        when(creativeRepository.findByClientIdAndProductIdAndStatusIn(eq(CLIENT_ID), eq(PRODUCT_ID), any()))
                .thenReturn(List.of(first, second));

        listener.onPriceChanged(event());

        verify(approvalRepository, times(2)).save(approvalCaptor.capture());
        assertThat(approvalCaptor.getAllValues())
                .allSatisfy(record -> {
                    assertThat(record.getAction()).isEqualTo(ApprovalAction.MARKED_OUTDATED);
                    assertThat(record.getClientId()).isEqualTo(CLIENT_ID);
                    assertThat(record.getVersionNo()).isEqualTo(2);
                });
        verify(auditService).record(eq(AuditCategory.PRICE_CHANGE), eq(CLIENT_ID), eq(1L), any());
        verify(auditService).record(eq(AuditCategory.PRICE_CHANGE), eq(CLIENT_ID), eq(2L), any());
        verify(eventPublisher, times(2)).publishEvent(any(CreativeOutdatedEvent.class));
    }

    @Test
    void theAgencyTeamIsToldOnceWithTheCount() {
        when(creativeRepository.findByClientIdAndProductIdAndStatusIn(eq(CLIENT_ID), eq(PRODUCT_ID), any()))
                .thenReturn(List.of(creative(1L, CreativeStatus.APPROVED), creative(2L, CreativeStatus.APPROVED)));

        listener.onPriceChanged(event());

        verify(notificationService).notifyAgencyTeam(eq(CLIENT_ID), notificationCaptor.capture());
        assertThat(notificationCaptor.getValue().type()).isEqualTo(NotificationType.OUTDATED);
        assertThat(notificationCaptor.getValue().title()).contains("2 creative(s) outdated");
    }

    @Test
    void aProductWithoutLiveCreativesChangesNothing() {
        when(creativeRepository.findByClientIdAndProductIdAndStatusIn(eq(CLIENT_ID), eq(PRODUCT_ID), any()))
                .thenReturn(List.of());

        listener.onPriceChanged(event());

        verify(creativeRepository, never()).save(any());
        verifyNoInteractions(approvalRepository, eventPublisher, notificationService, auditService);
    }
}
