package com.example.employeemanager;

import com.example.employeemanager.config.AppConfig;
import com.example.employeemanager.exception.ConfigurationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Application entry point.
 *
 * <p>Start-up sequence: load configuration &rarr; start the connection pool &rarr; run Flyway migrations &rarr;
 * show the menu. On exit the pool is closed (try-with-resources) and a final log line is written.
 */
public final class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    private Main() {
    }

    public static void main(String[] args) {
        log.info("Employee Database Manager starting");
        int exitCode = 0;
        try {
            AppConfig config = AppConfig.fromEnvironment();
            log.info("Configuration loaded: {}", config); // toString() masks the password
            try (ApplicationContext context = new ApplicationContext(config, System.in, System.out)) {
                context.run();
            }
        } catch (ConfigurationException e) {
            log.error("Configuration problem: {}", e.getMessage());
            System.err.println("Configuration problem: " + e.getMessage());
            exitCode = 2;
        } catch (RuntimeException e) {
            log.error("Application failed to start or crashed", e);
            System.err.println("Could not start the application: " + rootMessage(e));
            System.err.println("Is PostgreSQL running (docker compose up -d) and are the DB_* settings correct?");
            System.err.println("Details were written to logs/employee-manager.log");
            exitCode = 1;
        }
        log.info("Employee Database Manager stopped");
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }

    private static String rootMessage(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        return root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
    }
}
