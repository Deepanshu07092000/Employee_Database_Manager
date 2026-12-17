package com.example.employeemanager.config;

import com.example.employeemanager.exception.ConfigurationException;
import com.example.employeemanager.util.DotEnvLoader;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Immutable application configuration read from the environment.
 *
 * <p>Resolution order for every setting: real environment variable, then the {@code .env} file in the working
 * directory, then the default. The database password has <b>no default</b> and no credential is stored in source code.
 *
 * <p>{@link #toString()} deliberately omits the password so the configuration can be logged safely.
 *
 * @param dbHost                 PostgreSQL host
 * @param dbPort                 PostgreSQL port
 * @param dbName                 database name
 * @param dbUser                 dedicated application user (not the PostgreSQL superuser)
 * @param dbPassword             password of the application user
 * @param poolMaxSize            HikariCP maximum pool size
 * @param poolMinIdle            HikariCP minimum idle connections
 * @param poolConnectionTimeoutMs how long a caller waits for a free connection
 * @param poolIdleTimeoutMs      how long an idle connection above the minimum may live
 * @param batchSize              default JDBC batch chunk size
 */
public record AppConfig(
        String dbHost,
        int dbPort,
        String dbName,
        String dbUser,
        String dbPassword,
        int poolMaxSize,
        int poolMinIdle,
        long poolConnectionTimeoutMs,
        long poolIdleTimeoutMs,
        int batchSize) {

    /** Loads the configuration from environment variables and the optional {@code .env} file. */
    public static AppConfig fromEnvironment() {
        Map<String, String> merged = new HashMap<>(DotEnvLoader.load(Path.of(".env")));
        merged.putAll(System.getenv());
        return from(merged);
    }

    /**
     * Builds the configuration from an arbitrary key/value map (used directly by tests).
     *
     * @throws ConfigurationException if DB_PASSWORD is missing or a numeric value is malformed
     */
    public static AppConfig from(Map<String, String> env) {
        String password = env.get("DB_PASSWORD");
        if (password == null || password.isBlank()) {
            throw new ConfigurationException(
                    "DB_PASSWORD is not set. Copy .env.example to .env and set it, or export DB_PASSWORD.");
        }
        return new AppConfig(
                get(env, "DB_HOST", "localhost"),
                intValue(env, "DB_PORT", 5432),
                get(env, "DB_NAME", "employee_db"),
                get(env, "DB_USER", "emp_app"),
                password,
                intValue(env, "DB_POOL_MAX_SIZE", 10),
                intValue(env, "DB_POOL_MIN_IDLE", 2),
                intValue(env, "DB_POOL_CONNECTION_TIMEOUT_MS", 10_000),
                intValue(env, "DB_POOL_IDLE_TIMEOUT_MS", 600_000),
                intValue(env, "BATCH_SIZE", 500));
    }

    /** @return a copy pointing at a different database (used by integration tests) */
    public AppConfig withDatabaseName(String otherDatabase) {
        return new AppConfig(dbHost, dbPort, otherDatabase, dbUser, dbPassword, poolMaxSize, poolMinIdle,
                poolConnectionTimeoutMs, poolIdleTimeoutMs, batchSize);
    }

    /** @return the JDBC URL; it never contains credentials */
    public String jdbcUrl() {
        return "jdbc:postgresql://" + dbHost + ":" + dbPort + "/" + dbName;
    }

    @Override
    public String toString() {
        return "AppConfig[url=" + jdbcUrl() + ", user=" + dbUser + ", password=****"
                + ", poolMaxSize=" + poolMaxSize + ", poolMinIdle=" + poolMinIdle
                + ", connectionTimeoutMs=" + poolConnectionTimeoutMs
                + ", idleTimeoutMs=" + poolIdleTimeoutMs + ", batchSize=" + batchSize + "]";
    }

    private static String get(Map<String, String> env, String key, String fallback) {
        String value = env.get(key);
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static int intValue(Map<String, String> env, String key, int fallback) {
        String value = env.get(key);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            if (parsed <= 0) {
                throw new ConfigurationException(key + " must be a positive number");
            }
            return parsed;
        } catch (NumberFormatException e) {
            throw new ConfigurationException(key + " must be a number, but was: " + value);
        }
    }
}
