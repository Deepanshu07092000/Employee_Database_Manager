package com.example.employeemanager.exception;

/**
 * Signals a failure of transaction management: rollbacks, serialization failures and deadlocks.
 *
 * <p>{@link #isRetryable()} is {@code true} for PostgreSQL SQLState {@code 40001} (serialization_failure)
 * and {@code 40P01} (deadlock_detected). Both mean "the work was valid, but it conflicted with a concurrent
 * transaction; run the whole transaction again".
 */
public class TransactionException extends EmployeeManagerException {

    private static final long serialVersionUID = 1L;

    private final boolean retryable;

    public TransactionException(String message, Throwable cause, boolean retryable) {
        super(message, cause);
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
