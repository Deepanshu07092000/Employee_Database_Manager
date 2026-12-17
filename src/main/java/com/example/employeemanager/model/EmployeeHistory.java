package com.example.employeemanager.model;

import java.time.OffsetDateTime;

/**
 * Immutable representation of a row in {@code employee_history}: one department transfer.
 *
 * @param historyId       generated primary key ({@code null} before the row is saved)
 * @param employeeId      the transferred employee
 * @param oldDepartmentId department before the transfer (may be {@code null})
 * @param newDepartmentId department after the transfer
 * @param changedAt       timestamp assigned by the database
 * @param remarks         free-text reason for the transfer
 */
public record EmployeeHistory(
        Long historyId,
        long employeeId,
        Integer oldDepartmentId,
        int newDepartmentId,
        OffsetDateTime changedAt,
        String remarks) {

    /** Creates a history entry that has not been saved yet. */
    public static EmployeeHistory create(long employeeId, Integer oldDepartmentId, int newDepartmentId, String remarks) {
        return new EmployeeHistory(null, employeeId, oldDepartmentId, newDepartmentId, null, remarks);
    }
}
