package com.example.employeemanager.exception;

/**
 * Root of the application's exception hierarchy.
 *
 * <p>All custom exceptions are <em>unchecked</em>: the DAO layer throws the checked
 * {@link java.sql.SQLException}, and the service layer translates it into one of these
 * meaningful runtime exceptions so that presentation code never has to deal with JDBC details.
 */
public class EmployeeManagerException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public EmployeeManagerException(String message) {
        super(message);
    }

    public EmployeeManagerException(String message, Throwable cause) {
        super(message, cause);
    }
}
