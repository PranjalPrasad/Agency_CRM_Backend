package com.DM.CRM.dto.responseDto;

import java.time.Instant;

public record ClientHistoryResponse(Long id, Long clientId, String client, String action, String detail,
                                    String who, Instant at) {
}