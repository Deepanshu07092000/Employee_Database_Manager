package com.example.employeemanager.config;

import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs the Flyway migrations found in {@code src/main/resources/db/migration}.
 *
 * <p>Flyway records every applied script (name, checksum, time) in the {@code flyway_schema_history} table, applies
 * only the scripts that are new, and refuses to start if an already applied script has been edited. Running this
 * at startup guarantees that the application always sees the schema it was written for.
 */
public final class DatabaseInitializer {

    private static final Logger log = LoggerFactory.getLogger(DatabaseInitializer.class);

    private DatabaseInitializer() {
    }

    /**
     * Applies all pending migrations.
     *
     * @param dataSource the pool to migrate through (the application user must own the schema)
     * @return the number of migrations that were executed in this run
     */
    public static int migrate(DataSource dataSource) {
        log.info("Database initialization: running Flyway migrations from classpath:db/migration");
        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .load();
        MigrateResult result = flyway.migrate();
        log.info("Flyway finished: {} migration(s) executed, schema version is now {}",
                result.migrationsExecuted, result.targetSchemaVersion);
        return result.migrationsExecuted;
    }
}
