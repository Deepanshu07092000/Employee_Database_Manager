package com.example.employeemanager.exception;

import java.sql.SQLException;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Translates low-level {@link SQLException}s into the application's own exceptions.
 *
 * <p>PostgreSQL reports the <em>kind</em> of failure in the five-character SQLState, which is far more
 * reliable than parsing message text:
 * <ul>
 *   <li>{@code 23505} unique_violation &rarr; {@link DuplicateEmployeeException} (for the e-mail constraint)</li>
 *   <li>{@code 23503} foreign_key_violation &rarr; {@link InvalidEmployeeDataException}</li>
 *   <li>{@code 23514} check_violation &rarr; {@link InvalidEmployeeDataException}</li>
 *   <li>{@code 23502} not_null_violation &rarr; {@link InvalidEmployeeDataException}</li>
 *   <li>{@code 40001} serialization_failure / {@code 40P01} deadlock_detected &rarr; retryable {@link TransactionException}</li>
 *   <li>anything else &rarr; {@link DatabaseOperationException}</li>
 * </ul>
 * The original SQLException is always kept as the cause so no diagnostic information is lost.
 */
public class DatabaseExceptionTranslator {

    public static final String UNIQUE_VIOLATION = "23505";
    public static final String FOREIGN_KEY_VIOLATION = "23503";
    public static final String CHECK_VIOLATION = "23514";
    public static final String NOT_NULL_VIOLATION = "23502";
    public static final String SERIALIZATION_FAILURE = "40001";
    public static final String DEADLOCK_DETECTED = "40P01";

    private static final Logger log = LoggerFactory.getLogger(DatabaseExceptionTranslator.class);

    /**
     * Converts a JDBC failure into an application exception.
     *
     * @param operation short description of what was being attempted (used in messages and logs)
     * @param e         the original JDBC exception (never {@code null})
     * @return the translated exception; the caller should {@code throw} it
     */
    public RuntimeException translate(String operation, SQLException e) {
        String state = e.getSQLState();
        String constraint = constraintName(e);
        RuntimeException translated = build(operation, e, state, constraint);
        log.warn("Translated SQLException during '{}' [SQLState={}] into {}",
                operation, state, translated.getClass().getSimpleName());
        return translated;
    }

    /** @return {@code true} if the SQLState says the transaction may safely be retried from the start */
    public static boolean isRetryable(SQLException e) {
        return SERIALIZATION_FAILURE.equals(e.getSQLState()) || DEADLOCK_DETECTED.equals(e.getSQLState());
    }

    private RuntimeException build(String operation, SQLException e, String state, String constraint) {
        if (state == null) {
            return new DatabaseOperationException("Database error during " + operation, e, null);
        }
        return switch (state) {
            case UNIQUE_VIOLATION -> isEmailConstraint(constraint, e)
                    ? new DuplicateEmployeeException("An employee with the same e-mail address already exists", e)
                    : new DatabaseOperationException(
                            "A unique constraint was violated" + suffix(constraint), e, state);
            case FOREIGN_KEY_VIOLATION -> new InvalidEmployeeDataException(
                    "Referenced record does not exist or is still in use" + suffix(constraint), e);
            case CHECK_VIOLATION -> new InvalidEmployeeDataException(
                    "A value violates a database check constraint" + suffix(constraint), e);
            case NOT_NULL_VIOLATION -> new InvalidEmployeeDataException(
                    "A required value is missing", e);
            case SERIALIZATION_FAILURE, DEADLOCK_DETECTED -> new TransactionException(
                    "Transaction conflicted with a concurrent transaction during " + operation
                            + " (SQLState " + state + "); it can be retried", e, true);
            default -> new DatabaseOperationException(
                    "Database error during " + operation + " (SQLState " + state + ")", e, state);
        };
    }

    private static boolean isEmailConstraint(String constraint, SQLException e) {
        if (constraint != null) {
            return constraint.toLowerCase().contains("email");
        }
        return e.getMessage() != null && e.getMessage().toLowerCase().contains("email");
    }

    /** Reads the violated constraint name from the PostgreSQL server message, when the driver provides it. */
    private static String constraintName(SQLException e) {
        if (e instanceof PSQLException psql) {
            ServerErrorMessage server = psql.getServerErrorMessage();
            if (server != null) {
                return server.getConstraint();
            }
        }
        return null;
    }

    private static String suffix(String constraint) {
        return constraint == null ? "" : " (constraint " + constraint + ")";
    }
}
