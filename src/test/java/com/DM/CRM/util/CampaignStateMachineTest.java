package com.DM.CRM.util;

import com.DM.CRM.enums.CampaignStatus;
import com.DM.CRM.exception.ConflictException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Draft, Waiting for approval, Approved, Scheduled, Active, Paused, Completed: only these moves are allowed.
 * The table below is written out on purpose (not copied from the class), so a wrong change in the class fails here.
 */
class CampaignStateMachineTest {

    private static final Map<CampaignStatus, Set<CampaignStatus>> EXPECTED = Map.of(
            CampaignStatus.DRAFT, Set.of(CampaignStatus.WAITING_FOR_APPROVAL),
            CampaignStatus.WAITING_FOR_APPROVAL, Set.of(CampaignStatus.APPROVED, CampaignStatus.DRAFT),
            CampaignStatus.APPROVED, Set.of(CampaignStatus.SCHEDULED, CampaignStatus.ACTIVE, CampaignStatus.WAITING_FOR_APPROVAL),
            CampaignStatus.SCHEDULED, Set.of(CampaignStatus.ACTIVE, CampaignStatus.APPROVED, CampaignStatus.WAITING_FOR_APPROVAL),
            CampaignStatus.ACTIVE, Set.of(CampaignStatus.PAUSED, CampaignStatus.COMPLETED),
            CampaignStatus.PAUSED, Set.of(CampaignStatus.ACTIVE, CampaignStatus.COMPLETED),
            CampaignStatus.COMPLETED, Set.of());

    @Test
    void everyMoveIsAllowedOrRefusedExactlyAsTheTableSays() {
        for (CampaignStatus from : CampaignStatus.values()) {
            for (CampaignStatus to : CampaignStatus.values()) {
                boolean expected = EXPECTED.get(from).contains(to);
                assertThat(CampaignStateMachine.canMove(from, to))
                        .as(from + " -> " + to)
                        .isEqualTo(expected);
            }
        }
    }

    @Test
    void aCampaignCannotGoLiveWithoutApproval() {
        List<CampaignStatus> notApproved = List.of(CampaignStatus.DRAFT, CampaignStatus.WAITING_FOR_APPROVAL);
        for (CampaignStatus from : notApproved) {
            assertThat(CampaignStateMachine.canMove(from, CampaignStatus.ACTIVE)).as(from + " -> ACTIVE").isFalse();
        }
    }

    @Test
    void aCompletedCampaignNeverMovesAgain() {
        for (CampaignStatus to : CampaignStatus.values()) {
            assertThat(CampaignStateMachine.canMove(CampaignStatus.COMPLETED, to)).isFalse();
        }
    }

    @Test
    void assertCanMoveThrowsConflictWithBothLabels() {
        assertThatThrownBy(() -> CampaignStateMachine.assertCanMove(CampaignStatus.DRAFT, CampaignStatus.ACTIVE))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Draft")
                .hasMessageContaining("Active");
    }

    @Test
    void assertCanMoveAcceptsAllowedMove() {
        assertThatCode(() -> CampaignStateMachine.assertCanMove(CampaignStatus.ACTIVE, CampaignStatus.PAUSED))
                .doesNotThrowAnyException();
    }
}
