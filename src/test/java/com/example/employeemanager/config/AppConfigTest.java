package com.example.employeemanager.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.example.employeemanager.exception.ConfigurationException;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AppConfigTest {

    @Test
    void usesDefaultsForOptionalSettings() {
        AppConfig config = AppConfig.from(Map.of("DB_PASSWORD", "pw"));
        assertEquals("localhost", config.dbHost());
        assertEquals(5432, config.dbPort());
        assertEquals("employee_db", config.dbName());
        assertEquals("emp_app", config.dbUser());
        assertEquals(10, config.poolMaxSize());
        assertEquals("jdbc:postgresql://localhost:5432/employee_db", config.jdbcUrl());
    }

    @Test
    void passwordIsRequired() {
        assertThrows(ConfigurationException.class, () -> AppConfig.from(Map.of()));
        assertThrows(ConfigurationException.class, () -> AppConfig.from(Map.of("DB_PASSWORD", "  ")));
    }

    @Test
    void malformedNumbersAreRejected() {
        assertThrows(ConfigurationException.class, () -> AppConfig.from(Map.of("DB_PASSWORD", "x", "DB_PORT", "abc")));
        assertThrows(ConfigurationException.class, () -> AppConfig.from(Map.of("DB_PASSWORD", "x", "BATCH_SIZE", "0")));
    }

    @Test
    void toStringNeverContainsThePassword() {
        AppConfig config = AppConfig.from(Map.of("DB_PASSWORD", "super-secret-value"));
        assertFalse(config.toString().contains("super-secret-value"));
        assertFalse(config.jdbcUrl().contains("super-secret-value"));
    }

    @Test
    void withDatabaseNameKeepsOtherSettings() {
        AppConfig config = AppConfig.from(Map.of("DB_PASSWORD", "pw", "DB_HOST", "db.internal")).withDatabaseName("other");
        assertEquals("other", config.dbName());
        assertEquals("db.internal", config.dbHost());
    }
}
