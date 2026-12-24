package com.DM.CRM.enums;

/**
 * Status of users, clients, products and other master records.
 */
public enum EntityStatus {

    ACTIVE("Active"),
    INACTIVE("Inactive"),
    INVITED("Invited"),
    DISABLED("Disabled"),
    ARCHIVED("Archived"),
    PAUSED("Paused"),
    COMPLETED("Completed");

    private final String label;

    EntityStatus(String label) {
        this.label = label;
    }

    /** Text exactly as the frontend screens show it. */
    public String getLabel() {
        return label;
    }

    public static EntityStatus fromLabel(String label) {
        for (EntityStatus value : values()) {
            if (value.label.equalsIgnoreCase(label) || value.name().equalsIgnoreCase(label)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unknown EntityStatus: " + label);
    }
}