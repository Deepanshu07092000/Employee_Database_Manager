package com.example.employeemanager.dao.impl;

import com.example.employeemanager.dao.EmployeeHistoryDao;
import com.example.employeemanager.model.EmployeeHistory;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** Core JDBC implementation of {@link EmployeeHistoryDao}. */
public class JdbcEmployeeHistoryDao implements EmployeeHistoryDao {

    private static final String COLUMNS =
            "history_id, employee_id, old_department_id, new_department_id, changed_at, remarks";

    @Override
    public EmployeeHistory insert(Connection connection, EmployeeHistory history) throws SQLException {
        String sql = "INSERT INTO employee_history (employee_id, old_department_id, new_department_id, remarks) "
                + "VALUES (?, ?, ?, ?) RETURNING history_id, changed_at";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, history.employeeId());
            if (history.oldDepartmentId() == null) {
                ps.setNull(2, Types.INTEGER); // NULL must be bound explicitly with its SQL type
            } else {
                ps.setInt(2, history.oldDepartmentId());
            }
            ps.setInt(3, history.newDepartmentId());
            ps.setString(4, history.remarks());
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new EmployeeHistory(rs.getLong("history_id"), history.employeeId(), history.oldDepartmentId(),
                        history.newDepartmentId(), rs.getObject("changed_at", OffsetDateTime.class), history.remarks());
            }
        }
    }

    @Override
    public List<EmployeeHistory> findByEmployeeId(Connection connection, long employeeId) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM employee_history WHERE employee_id = ? ORDER BY changed_at DESC, history_id DESC";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, employeeId);
            return read(ps);
        }
    }

    @Override
    public List<EmployeeHistory> findRecent(Connection connection, int limit) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM employee_history ORDER BY changed_at DESC, history_id DESC LIMIT ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, limit);
            return read(ps);
        }
    }

    private static List<EmployeeHistory> read(PreparedStatement ps) throws SQLException {
        List<EmployeeHistory> result = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int oldDept = rs.getInt("old_department_id");
                Integer old = rs.wasNull() ? null : oldDept; // wasNull() distinguishes SQL NULL from 0
                result.add(new EmployeeHistory(rs.getLong("history_id"), rs.getLong("employee_id"), old,
                        rs.getInt("new_department_id"), rs.getObject("changed_at", OffsetDateTime.class),
                        rs.getString("remarks")));
            }
        }
        return result;
    }
}
