package com.DM.CRM.dto.requestDto;

import jakarta.validation.constraints.NotNull;

public record ImportCommitRequest(@NotNull Long importId) {
}