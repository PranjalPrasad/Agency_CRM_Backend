package com.DM.CRM.dto.responseDto;

import java.util.List;

/** Right column of the client detail page. */
public record ClientSideResponse(ClientDelayResponse delay,
                                 List<UpcomingPostResponse> upcomingPosts,
                                 List<PendingApprovalResponse> pendingApprovals) {
}