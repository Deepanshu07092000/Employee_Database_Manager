package com.example.employeemanager.support;

import com.example.employeemanager.config.AppConfig;
import com.example.employeemanager.config.DataSourceFactory;
import com.example.employeemanager.config.DatabaseInitializer;
import com.example.employeemanager.util.DotEnvLoader;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;

/**
 * Base class for tests that talk to a REAL PostgreSQL database (no H2: its behaviour differs from PostgreSQL in
 * exactly the areas these tests care about: SQLState codes, isolation levels, identity columns, constraints).
 *
 * <p>Connection settings come from the same variables as the application (DB_HOST, DB_PORT, DB_USER, DB_PASSWORD, from
 * the environment or the {@code .env} file) but the database is {@code TEST_DB_NAME} (default {@code employee_db_test}).
 * Flyway migrates it before the tests, and the data tables are emptied before every test.
 *
 * <p>If the database cannot be reached the tests are <b>skipped</b>, with the reason shown. Set the environment variable
 * {@code TEST_REQUIRE_DB=true} to make that a failure instead (useful in CI).
 */
public abstract class IntegrationTestBase {

    private static HikariDataSource dataSource;
    private static AppConfig config;

    @BeforeAll
    static void startDatabase() {
        Map<String, String> env = new HashMap<>(DotEnvLoader.load(Path.of(".env")));
        env.putAll(System.getenv());
        String problem = null;
        try {
            AppConfig base = AppConfig.from(env);
            String testDb = env.getOrDefault("TEST_DB_NAME", "employee_db_test");
            AppConfig c = base.withDatabaseName(testDb);
            config = new AppConfig(c.dbHost(), c.dbPort(), c.dbName(), c.dbUser(), c.dbPassword(), 10, 1, 3_000,
                    600_000, c.batchSize());
            dataSource = DataSourceFactory.create(config);
            DatabaseInitializer.migrate(dataSource);
        } catch (RuntimeException e) {
            problem = e.getClass().getSimpleName() + ": " + e.getMessage();
            if (dataSource != null) {
                dataSource.close();
                dataSource = null;
            }
        }
        if (problem != null) {
            if ("true".equalsIgnoreCase(env.get("TEST_REQUIRE_DB"))) {
                Assertions.fail("PostgreSQL is required (TEST_REQUIRE_DB=true) but unavailable: " + problem);
            }
            Assumptions.assumeTrue(false, "PostgreSQL integration tests skipped - " + problem);
        }
    }

    @AfterAll
    static void stopDatabase() {
        if (dataSource != null) {
            dataSource.close();
            dataSource = null;
        }
    }

    /** Empties the data tables (departments from the V5 migration are kept). */
    @BeforeEach
    void cleanTables() throws SQLException {
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            st.execute("TRUNCATE TABLE employee_history, employee RESTART IDENTITY CASCADE");
        }
    }

    protected static HikariDataSource dataSource() {
        return dataSource;
    }

    protected static AppConfig config() {
        return config;
    }
}
