package com.DM.CRM.enums;

/**
 * Type of a row in the client communication timeline.
 */
public enum CommunicationType {

    MEETING("Meeting", true),
    WHATSAPP("WhatsApp", true),
    EMAIL("Email", true),
    FEEDBACK("Feedback", false),
    REQUIREMENT_CHANGE("Requirement change", false),
    APPROVAL("Approval", false),
    COMMITMENT("Commitment", false),
    NOTE("Note", true),
    CALL("Call", true),
    WORK_DONE("Work done", false);

    private final String label;
    private final boolean channel;

    CommunicationType(String label, boolean channel) {
        this.label = label;
        this.channel = channel;
    }

    /** Text exactly as the frontend screens show it. */
    public String getLabel() {
        return label;
    }

    /** True for Meeting, WhatsApp, Email: the type itself is the channel, so "via" is not used. */
    public boolean isChannel() {
        return channel;
    }

    public static CommunicationType fromLabel(String label) {
        for (CommunicationType value : values()) {
            if (value.label.equalsIgnoreCase(label) || value.name().equalsIgnoreCase(label)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unknown CommunicationType: " + label);
    }
}