package com.example.employeemanager.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.employeemanager.support.IntegrationTestBase;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Verifies the schema produced by the Flyway migrations. */
class MigrationIntegrationTest extends IntegrationTestBase {

    private Set<String> names(String sql) throws SQLException {
        Set<String> result = new HashSet<>();
        try (Connection c = dataSource().getConnection(); PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(rs.getString(1));
            }
        }
        return result;
    }

    @Test
    void tablesConstraintsAndIndexesExist() throws SQLException {
        Set<String> tables = names("SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'");
        assertTrue(tables.containsAll(Set.of("department", "employee", "employee_history")), tables.toString());

        Set<String> constraints = names("SELECT conname FROM pg_constraint");
        assertTrue(constraints.containsAll(Set.of("uq_department_name", "uq_employee_email",
                "ck_employee_salary_non_negative", "fk_employee_department", "fk_history_employee")), constraints.toString());

        Set<String> indexes = names("SELECT indexname FROM pg_indexes WHERE schemaname = 'public'");
        assertTrue(indexes.containsAll(Set.of("idx_employee_department_id", "idx_employee_last_name",
                "idx_history_employee_id")), indexes.toString());
    }

    @Test
    void initialDepartmentsAreLoaded() throws SQLException {
        assertEquals(8, names("SELECT department_name FROM department").size());
    }
}
