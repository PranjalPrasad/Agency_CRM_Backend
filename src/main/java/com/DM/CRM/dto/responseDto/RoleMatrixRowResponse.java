package com.DM.CRM.dto.responseDto;

import java.util.List;

/** One module row. levels has one value per role, in the same order as RoleMatrixResponse.roles. */
public record RoleMatrixRowResponse(
        String module,
        List<String> levels) {
}
