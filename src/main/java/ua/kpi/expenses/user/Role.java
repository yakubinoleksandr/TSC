package ua.kpi.expenses.user;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * User roles of the role-based access control model.
 */
public enum Role {
    USER("user"),
    AUDITOR("auditor"),
    ADMIN("admin");

    private final String value;

    Role(String value) {
        this.value = value;
    }

    /**
     * Returns the lower-case name used in JSON, JWT claims and the database.
     *
     * @return role name
     */
    @JsonValue
    public String value() {
        return value;
    }

    /**
     * Parses a role from its textual name (case-insensitive).
     *
     * @param text role name
     * @return matching role
     */
    public static Role fromValue(String text) {
        for (Role role : values()) {
            if (role.value.equalsIgnoreCase(text)) {
                return role;
            }
        }
        throw new IllegalArgumentException("Unknown role: " + text);
    }
}
