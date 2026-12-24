package com.DM.CRM.dto.requestDto;

/** Query parameters of GET /api/clients. All optional. status is the enum name, manager is the manager's name. */
public record ClientListFilter(
        String q,
        String status,
        String industry,
        String country,
        String manager,
        Long managerId,
        String sort,
        Integer page,
        Integer size) {
}