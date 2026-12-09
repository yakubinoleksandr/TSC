package ua.kpi.expenses.security;

/**
 * User roles (as reported by the User Service).
 */
public enum Role {
    USER("user"),
    AUDITOR("auditor"),
    ADMIN("admin");

    private final String value;

    Role(String value) {
        this.value = value;
    }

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
