package com.example.employeemanager.exception;

/** Thrown when an insert or update violates the unique constraint on the employee e-mail address. */
public class DuplicateEmployeeException extends EmployeeManagerException {

    private static final long serialVersionUID = 1L;

    public DuplicateEmployeeException(String message, Throwable cause) {
        super(message, cause);
    }
}
