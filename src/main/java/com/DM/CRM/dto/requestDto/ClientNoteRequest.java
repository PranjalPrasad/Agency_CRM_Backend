package com.DM.CRM.dto.requestDto;

import jakarta.validation.constraints.Size;

/** A quick update. The history box sends {type, text}; the timeline form sends {type, note}. */
public record ClientNoteRequest(
        @Size(max = 30) String type,
        @Size(max = 4000) String text,
        @Size(max = 4000) String note) {
}