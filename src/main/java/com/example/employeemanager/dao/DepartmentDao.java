package com.example.employeemanager.dao;

import com.example.employeemanager.model.Department;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * Data access contract for the {@code department} table.
 * Every method receives the {@link Connection} to use, so the caller decides which transaction it joins.
 */
public interface DepartmentDao {

    /** @return all departments ordered by name */
    List<Department> findAll(Connection connection) throws SQLException;

    /** @return the department, or empty if the id is unknown */
    Optional<Department> findById(Connection connection, int departmentId) throws SQLException;
}
