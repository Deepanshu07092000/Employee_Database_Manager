package com.example.employeemanager.dao;

import com.example.employeemanager.model.EmployeeHistory;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/** Data access contract for the {@code employee_history} table. */
public interface EmployeeHistoryDao {

    /** Inserts a history row and returns it with its generated id and timestamp. */
    EmployeeHistory insert(Connection connection, EmployeeHistory history) throws SQLException;

    /** @return the history of one employee, newest first */
    List<EmployeeHistory> findByEmployeeId(Connection connection, long employeeId) throws SQLException;

    /** @return the most recent transfers of all employees, newest first */
    List<EmployeeHistory> findRecent(Connection connection, int limit) throws SQLException;
}
