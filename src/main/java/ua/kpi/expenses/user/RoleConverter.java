package ua.kpi.expenses.user;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * Stores roles as lower-case strings ('user', 'auditor', 'admin').
 */
@Converter
public class RoleConverter implements AttributeConverter<Role, String> {

    @Override
    public String convertToDatabaseColumn(Role role) {
        return role == null ? null : role.value();
    }

    @Override
    public Role convertToEntityAttribute(String value) {
        return value == null ? null : Role.fromValue(value);
    }
}
