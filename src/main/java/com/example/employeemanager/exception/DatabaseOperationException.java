package com.example.employeemanager.exception;

/**
 * Wraps any database failure that has no more specific meaning (connection problems, syntax errors, ...).
 * The original {@link java.sql.SQLException} is always preserved as the cause and its SQLState is exposed.
 */
public class DatabaseOperationException extends EmployeeManagerException {

    private static final long serialVersionUID = 1L;

    private final String sqlState;

    public DatabaseOperationException(String message, Throwable cause, String sqlState) {
        super(message, cause);
        this.sqlState = sqlState;
    }

    /** @return the five-character SQLState reported by PostgreSQL, or {@code null} if unavailable */
    public String getSqlState() {
        return sqlState;
    }
}
