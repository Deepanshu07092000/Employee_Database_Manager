package com.example.employeemanager.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * Immutable representation of a row in the {@code employee} table.
 *
 * <p>{@code departmentName} is not a column of the employee table; it is filled by the DAO from a
 * {@code JOIN} with {@code department} when reading, and is {@code null} for objects that have not been read yet.
 * {@code employeeId}, {@code createdAt} and {@code updatedAt} are {@code null} until the database assigns them.
 *
 * @param employeeId     generated primary key
 * @param firstName      first name
 * @param lastName       last name
 * @param email          unique e-mail address (stored in lower case)
 * @param salary         non-negative salary with two decimal places
 * @param departmentId   id of the owning department
 * @param departmentName name of the owning department (read-only convenience)
 * @param joiningDate    date the employee joined
 * @param createdAt      row creation timestamp
 * @param updatedAt      last modification timestamp
 */
public record Employee(
        Long employeeId,
        String firstName,
        String lastName,
        String email,
        BigDecimal salary,
        Integer departmentId,
        String departmentName,
        LocalDate joiningDate,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    /** Creates an employee that has not been saved yet (no id, timestamps or department name). */
    public static Employee create(String firstName, String lastName, String email,
                                  BigDecimal salary, Integer departmentId, LocalDate joiningDate) {
        return new Employee(null, firstName, lastName, email, salary, departmentId, null, joiningDate, null, null);
    }

    /** Returns a copy carrying the given primary key. */
    public Employee withEmployeeId(Long id) {
        return new Employee(id, firstName, lastName, email, salary, departmentId, departmentName,
                joiningDate, createdAt, updatedAt);
    }

    /** Returns a copy with trimmed names and a trimmed, lower-case e-mail address. */
    public Employee normalized() {
        return new Employee(employeeId,
                firstName == null ? null : firstName.trim(),
                lastName == null ? null : lastName.trim(),
                email == null ? null : email.trim().toLowerCase(),
                salary, departmentId, departmentName, joiningDate, createdAt, updatedAt);
    }

    /** @return "First Last" */
    public String fullName() {
        return firstName + " " + lastName;
    }
}
