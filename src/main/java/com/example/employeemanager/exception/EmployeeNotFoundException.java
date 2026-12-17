package com.example.employeemanager.exception;

/** Thrown when an operation refers to an employee id that does not exist. */
public class EmployeeNotFoundException extends EmployeeManagerException {

    private static final long serialVersionUID = 1L;

    private final long employeeId;

    public EmployeeNotFoundException(long employeeId) {
        super("Employee not found with id: " + employeeId);
        this.employeeId = employeeId;
    }

    public long getEmployeeId() {
        return employeeId;
    }
}
