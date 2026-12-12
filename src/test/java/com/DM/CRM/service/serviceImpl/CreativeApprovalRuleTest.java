package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.entity.Creative;
import com.DM.CRM.enums.CreativeStatus;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.ForbiddenException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.repository.CreativeRepository;
import com.DM.CRM.security.ClientAccessService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The approval rule behind "publish": only Approved creatives of THIS client may go live.
 * The other constructor arguments of CreativeServiceImpl are not needed for this method, so Mockito leaves them empty.
 */
@ExtendWith(MockitoExtension.class)
class CreativeApprovalRuleTest {

    private static final Long CLIENT_ID = 10L;

    @Mock
    private CreativeRepository creativeRepository;
    @Mock
    private ClientAccessService clientAccessService;

    @InjectMocks
    private CreativeServiceImpl creativeService;

    private static Creative creative(long id, String title, CreativeStatus status) {
        Creative creative = new Creative();
        ReflectionTestUtils.setField(creative, "id", id);
        creative.setClientId(CLIENT_ID);
        creative.setTitle(title);
        creative.setStatus(status);
        return creative;
    }

    @Test
    void allApprovedCreativesPass() {
        when(creativeRepository.findByClientIdAndIdIn(eq(CLIENT_ID), any()))
                .thenReturn(List.of(creative(1L, "A", CreativeStatus.APPROVED), creative(2L, "B", CreativeStatus.APPROVED)));

        assertThatCode(() -> creativeService.assertApprovedForPublish(CLIENT_ID, List.of(1L, 2L))).doesNotThrowAnyException();
        verify(clientAccessService).assertCanAccess(CLIENT_ID);
    }

    @Test
    void anOutdatedCreativeBlocksPublishAndIsNamed() {
        when(creativeRepository.findByClientIdAndIdIn(eq(CLIENT_ID), any()))
                .thenReturn(List.of(creative(1L, "Saree post", CreativeStatus.APPROVED),
                        creative(2L, "Diwali banner", CreativeStatus.OUTDATED)));

        assertThatThrownBy(() -> creativeService.assertApprovedForPublish(CLIENT_ID, List.of(1L, 2L)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("not approved")
                .hasMessageContaining("Diwali banner")
                .hasMessageContaining("Outdated")
                .hasMessageNotContaining("Saree post");
    }

    @Test
    void draftAndWaitingAndChangesRequestedAreAlsoBlocked() {
        for (CreativeStatus status : CreativeStatus.values()) {
            if (status == CreativeStatus.APPROVED) {
                continue;
            }
            when(creativeRepository.findByClientIdAndIdIn(eq(CLIENT_ID), any()))
                    .thenReturn(List.of(creative(1L, "X", status)));

            assertThatThrownBy(() -> creativeService.assertApprovedForPublish(CLIENT_ID, List.of(1L)))
                    .as("status " + status)
                    .isInstanceOf(ConflictException.class);
        }
    }

    @Test
    void aCampaignWithNoCreativesCannotGoLive() {
        assertThatThrownBy(() -> creativeService.assertApprovedForPublish(CLIENT_ID, List.of()))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> creativeService.assertApprovedForPublish(CLIENT_ID, null))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void aCreativeOfAnotherClientIsNotFound() {
        // only one of the two ids belongs to this client, so the repository returns one row
        when(creativeRepository.findByClientIdAndIdIn(eq(CLIENT_ID), any()))
                .thenReturn(List.of(creative(1L, "A", CreativeStatus.APPROVED)));

        assertThatThrownBy(() -> creativeService.assertApprovedForPublish(CLIENT_ID, List.of(1L, 99L)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void duplicateIdsAreCountedOnce() {
        when(creativeRepository.findByClientIdAndIdIn(eq(CLIENT_ID), any()))
                .thenReturn(List.of(creative(1L, "A", CreativeStatus.APPROVED)));

        assertThatCode(() -> creativeService.assertApprovedForPublish(CLIENT_ID, List.of(1L, 1L))).doesNotThrowAnyException();
    }

    @Test
    void anotherClientsStaffIsRefusedBeforeAnythingIsRead() {
        doThrow(new ForbiddenException("no access")).when(clientAccessService).assertCanAccess(CLIENT_ID);

        assertThatThrownBy(() -> creativeService.assertApprovedForPublish(CLIENT_ID, List.of(1L)))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(creativeRepository);
    }
}
