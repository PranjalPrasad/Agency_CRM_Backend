package com.DM.CRM.dto.responseDto;

import java.util.List;

/**
 * The "Access by module" table of the Users and roles page.
 * Levels: Full, Edit, Approve, Connect, Assigned, View, or "-" for no access.
 */
public record RoleMatrixResponse(
        List<String> roles,
        List<RoleMatrixRowResponse> rows) {
}
