package com.DM.CRM.dto.requestDto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The lead page sends the stage by name. */
public record LeadStageRequest(
        @NotBlank @Size(max = 60) String stage,
        @Size(max = 200) String lostReason) {
}