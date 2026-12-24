package com.DM.CRM.dto.responseDto;

import java.util.List;

public record ImportPreviewResponse(Long importId, int total, int valid, int invalid,
                                    List<ImportRowErrorResponse> errors, List<ClientImportRow> sample) {
}