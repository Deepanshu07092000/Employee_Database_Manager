package com.example.employeemanager.model;

import java.time.OffsetDateTime;

/**
 * Immutable representation of a row in the {@code department} table.
 *
 * @param departmentId   generated primary key
 * @param departmentName unique name
 * @param location       optional office location
 * @param createdAt      creation timestamp assigned by the database
 */
public record Department(int departmentId, String departmentName, String location, OffsetDateTime createdAt) {
}
