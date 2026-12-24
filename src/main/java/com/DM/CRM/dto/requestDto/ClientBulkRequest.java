package com.DM.CRM.dto.requestDto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ClientBulkRequest(@NotEmpty @Size(max = 100) List<@NotNull Long> ids) {
}