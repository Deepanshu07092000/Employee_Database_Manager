package com.example.employeemanager.exception;

/** Thrown when required configuration (for example DB_PASSWORD) is missing or malformed. */
public class ConfigurationException extends EmployeeManagerException {

    private static final long serialVersionUID = 1L;

    public ConfigurationException(String message) {
        super(message);
    }
}
