package com.example.employeemanager.jdbc;

import com.example.employeemanager.exception.DatabaseExceptionTranslator;
import com.example.employeemanager.exception.TransactionException;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Owns the lifecycle of connections and manual JDBC transactions.
 *
 * <p>Every transaction follows the same pattern, implemented once here instead of being repeated in each service:
 * <ol>
 *   <li>borrow a connection from the pool,</li>
 *   <li>{@code setAutoCommit(false)} - this <em>starts</em> the transaction; nothing is permanent yet,</li>
 *   <li>optionally {@code setTransactionIsolation(level)} (must happen before the first statement),</li>
 *   <li>run the work,</li>
 *   <li>{@code commit()} on success or {@code rollback()} on any failure,</li>
 *   <li>restore the connection's original settings and return it to the pool (via try-with-resources).</li>
 * </ol>
 */
public class TransactionManager {

    private static final Logger log = LoggerFactory.getLogger(TransactionManager.class);

    private final DataSource dataSource;
    private final DatabaseExceptionTranslator translator;

    public TransactionManager(DataSource dataSource, DatabaseExceptionTranslator translator) {
        this.dataSource = dataSource;
        this.translator = translator;
    }

    /**
     * Runs read-only work in auto-commit mode (each statement is its own tiny transaction).
     * Use for plain SELECTs where no multi-statement atomicity is needed.
     */
    public <T> T read(String operation, SqlWork<T> work) {
        return withConnection(operation, work::execute);
    }

    /**
     * Hands the caller a pooled connection and returns it afterwards. The caller is responsible for any
     * transaction handling (used by the batch processor, which commits per chunk).
     */
    public <T> T withConnection(String operation, SqlWork<T> work) {
        // try-with-resources: close() returns the connection to the pool even if the work throws.
        try (Connection connection = dataSource.getConnection()) {
            return work.execute(connection);
        } catch (SQLException e) {
            throw translator.translate(operation, e);
        }
    }

    /** Runs the work in one transaction using the database's default isolation level (READ COMMITTED in PostgreSQL). */
    public <T> T inTransaction(String operation, SqlWork<T> work) {
        return inTransaction(operation, null, work);
    }

    /**
     * Runs the work in one transaction.
     *
     * @param operation human readable name, used in logs and error messages
     * @param isolation a {@link Connection} isolation constant, or {@code null} to keep the default
     * @param work      the JDBC work; all statements share one connection and therefore one transaction
     * @return the result of the work
     * @throws RuntimeException the translated application exception when the work fails; the transaction is
     *                          rolled back first
     */
    public <T> T inTransaction(String operation, Integer isolation, SqlWork<T> work) {
        try (Connection connection = dataSource.getConnection()) {
            return runInTransaction(connection, operation, isolation, work);
        } catch (SQLException e) {
            // Only reached for failures obtaining/closing the connection or restoring its settings.
            throw translator.translate(operation, e);
        }
    }

    /**
     * Like {@link #inTransaction(String, Integer, SqlWork)}, but re-runs the <em>whole</em> transaction when PostgreSQL
     * reports a serialization failure (40001) or deadlock (40P01).
     *
     * <p>Retrying is only safe when the work has no side effects outside the database (no e-mails sent, no
     * counters incremented in memory), because the work may run several times.
     *
     * @param maxAttempts total number of attempts (first try included)
     */
    public <T> T inTransactionWithRetry(String operation, int isolation, int maxAttempts, SqlWork<T> work) {
        TransactionException last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return inTransaction(operation, isolation, work);
            } catch (TransactionException e) {
                if (!e.isRetryable()) {
                    throw e;
                }
                last = e;
                log.warn("Transaction '{}' failed with a retryable conflict (attempt {}/{})", operation, attempt, maxAttempts);
                pause(attempt);
            }
        }
        throw new TransactionException("Transaction '" + operation + "' still failing after " + maxAttempts
                + " attempts", last, false);
    }

    /** Exposes the translator for components that manage commits themselves (batch processing). */
    public RuntimeException translate(String operation, SQLException e) {
        return translator.translate(operation, e);
    }

    private <T> T runInTransaction(Connection connection, String operation, Integer isolation, SqlWork<T> work)
            throws SQLException {
        boolean originalAutoCommit = connection.getAutoCommit();
        int originalIsolation = connection.getTransactionIsolation();
        try {
            connection.setAutoCommit(false); // BEGIN: statements are now grouped until commit()/rollback()
            if (isolation != null) {
                connection.setTransactionIsolation(isolation); // allowed only before the first statement
            }
            log.info("Transaction started: {} (isolation={})", operation,
                    IsolationLevels.name(connection.getTransactionIsolation()));

            T result = work.execute(connection);

            connection.commit();
            log.info("Transaction committed: {}", operation);
            return result;
        } catch (SQLException e) {
            rollbackQuietly(connection, operation, e);
            throw translator.translate(operation, e);
        } catch (RuntimeException e) {
            rollbackQuietly(connection, operation, e);
            throw e;
        } finally {
            restoreSettings(connection, originalAutoCommit, originalIsolation);
        }
    }

    private void rollbackQuietly(Connection connection, String operation, Exception cause) {
        try {
            connection.rollback();
            log.warn("Transaction rolled back: {} (reason: {})", operation, cause.getClass().getSimpleName());
        } catch (SQLException rollbackFailure) {
            // Keep the original failure as the primary problem; record the rollback problem as suppressed.
            cause.addSuppressed(rollbackFailure);
            log.error("Rollback failed for transaction '{}'", operation, rollbackFailure);
        }
    }

    private void restoreSettings(Connection connection, boolean autoCommit, int isolation) {
        try {
            connection.setTransactionIsolation(isolation);
            connection.setAutoCommit(autoCommit);
        } catch (SQLException e) {
            log.warn("Could not restore connection settings before returning it to the pool", e);
        }
    }

    private static void pause(int attempt) {
        try {
            Thread.sleep(20L * attempt); // small linear back-off so the competing transaction can finish
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }
}
