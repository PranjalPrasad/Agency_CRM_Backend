package com.DM.CRM.service;

import com.DM.CRM.dto.responseDto.RoleMatrixResponse;

/** The permission table shown on the Users and roles page (same values as js/users.js). */
public interface RoleMatrixService {

    RoleMatrixResponse getMatrix();
}
