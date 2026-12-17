package com.example.employeemanager.exception;

import java.util.List;

/**
 * Thrown when input fails business validation, or when the database rejects data because of a
 * foreign key, check or not-null constraint.
 */
public class InvalidEmployeeDataException extends EmployeeManagerException {

    private static final long serialVersionUID = 1L;

    public InvalidEmployeeDataException(String message) {
        super(message);
    }

    public InvalidEmployeeDataException(String message, Throwable cause) {
        super(message, cause);
    }

    /** Builds one exception that lists every validation problem that was found. */
    public static InvalidEmployeeDataException ofErrors(List<String> errors) {
        return new InvalidEmployeeDataException("Invalid employee data: " + String.join("; ", errors));
    }
}
