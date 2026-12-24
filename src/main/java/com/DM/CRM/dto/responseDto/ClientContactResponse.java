package com.DM.CRM.dto.responseDto;

public record ClientContactResponse(
        Long id,
        Long clientId,
        String name,
        String designation,
        String role,
        String phone,
        String email,
        boolean primaryContact) {
}