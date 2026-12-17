package com.example.employeemanager.dao.impl;

import com.example.employeemanager.dao.DepartmentDao;
import com.example.employeemanager.model.Department;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Core JDBC implementation of {@link DepartmentDao}. */
public class JdbcDepartmentDao implements DepartmentDao {

    private static final String SELECT_ALL =
            "SELECT department_id, department_name, location, created_at FROM department ORDER BY department_name";
    private static final String SELECT_BY_ID =
            "SELECT department_id, department_name, location, created_at FROM department WHERE department_id = ?";

    @Override
    public List<Department> findAll(Connection connection) throws SQLException {
        List<Department> result = new ArrayList<>();
        // executeQuery(): used for SELECT statements, always returns a ResultSet (never null).
        try (PreparedStatement ps = connection.prepareStatement(SELECT_ALL);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(map(rs));
            }
        }
        return result;
    }

    @Override
    public Optional<Department> findById(Connection connection, int departmentId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(SELECT_BY_ID)) {
            ps.setInt(1, departmentId); // bound value: can never be interpreted as SQL
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    private static Department map(ResultSet rs) throws SQLException {
        return new Department(
                rs.getInt("department_id"),
                rs.getString("department_name"),
                rs.getString("location"),
                rs.getObject("created_at", OffsetDateTime.class));
    }
}
