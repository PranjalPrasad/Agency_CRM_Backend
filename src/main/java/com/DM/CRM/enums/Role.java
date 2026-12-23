package com.DM.CRM.enums;

/**
 * The 7 roles. Client roles are tied to exactly one client (users.client_id).
 * Agency roles see only the clients assigned to them in user_client_access (Agency admin sees all).
 */
public enum Role {

    /** Platform owner (belongs to the built-in platform workspace). No screen uses it until the Super Admin module (Module 1). */
    SUPER_ADMIN("Super admin", false),
    AGENCY_ADMIN("Agency admin", false),
    EXECUTIVE("Executive", false),
    DESIGNER("Designer", false),
    ACCOUNTANT("Accountant", false),
    CLIENT_ADMIN("Client admin", true),
    CLIENT_VIEWER("Client viewer", true);

    private final String label;
    private final boolean clientRole;

    Role(String label, boolean clientRole) {
        this.label = label;
        this.clientRole = clientRole;
    }

    /** Text exactly as the frontend screens show it. */
    public String getLabel() {
        return label;
    }

    /** True for Client admin and Client viewer. */
    public boolean isClientRole() {
        return clientRole;
    }

    /** True for the agency (staff) roles and the Super Admin. */
    public boolean isStaff() {
        return !clientRole;
    }

    /** Name used by Spring Security, for example ROLE_AGENCY_ADMIN. */
    public String getAuthority() {
        return "ROLE_" + name();
    }

    public static Role fromLabel(String label) {
        // names saved before V21
        if ("OWNER".equalsIgnoreCase(label)) {
            return AGENCY_ADMIN;
        }
        if ("MANAGER".equalsIgnoreCase(label) || "ADS_MANAGER".equalsIgnoreCase(label)) {
            return EXECUTIVE;
        }
        for (Role value : values()) {
            if (value.label.equalsIgnoreCase(label) || value.name().equalsIgnoreCase(label)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unknown Role: " + label);
    }
}