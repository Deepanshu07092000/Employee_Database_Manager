package com.example.employeemanager.dao;

import com.example.employeemanager.model.Employee;
import com.example.employeemanager.model.EmployeeSortColumn;
import com.example.employeemanager.model.SortDirection;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * Data access contract for the {@code employee} table.
 *
 * <p>Implementations contain only JDBC code: no business rules and no transaction control. Every method takes the
 * {@link Connection} to use, which is what allows the service layer to run several DAO calls in one transaction.
 * All methods throw the checked {@link SQLException}; translation happens in the service layer.
 */
public interface EmployeeDao {

    /** Inserts a row and returns the employee with its generated id and timestamps. */
    Employee insert(Connection connection, Employee employee) throws SQLException;

    /** @return the employee joined with its department name, or empty */
    Optional<Employee> findById(Connection connection, long employeeId) throws SQLException;

    /** @return one page of employees; sort column and direction come from allow-listed enums */
    List<Employee> findAll(Connection connection, EmployeeSortColumn sortColumn, SortDirection direction,
                           int limit, int offset) throws SQLException;

    /** @return one page of the employees of a department */
    List<Employee> findByDepartment(Connection connection, int departmentId, EmployeeSortColumn sortColumn,
                                    SortDirection direction, int limit, int offset) throws SQLException;

    /** @return total number of employees */
    long count(Connection connection) throws SQLException;

    /** @return number of employees in a department */
    long countByDepartment(Connection connection, int departmentId) throws SQLException;

    /** Updates name, e-mail and salary (not the department: transfers are recorded through a separate workflow). */
    int update(Connection connection, Employee employee) throws SQLException;

    /** @return rows deleted (0 or 1) */
    int deleteById(Connection connection, long employeeId) throws SQLException;

    /**
     * Reads the department of an employee and <b>locks the row</b> ({@code SELECT ... FOR UPDATE}) until the
     * transaction ends, so two concurrent transfers of the same employee cannot interleave.
     */
    Optional<Integer> findDepartmentIdForUpdate(Connection connection, long employeeId) throws SQLException;

    /** @return rows updated (0 or 1) */
    int updateDepartment(Connection connection, long employeeId, int newDepartmentId) throws SQLException;

    /** Locks and returns the ids of every employee in a department. */
    List<Long> findIdsByDepartmentForUpdate(Connection connection, int departmentId) throws SQLException;

    /** @return ids of all employees, or only those of one department when {@code departmentId} is not null */
    List<Long> findIds(Connection connection, Integer departmentId) throws SQLException;

    /**
     * Executes one JDBC batch (one chunk) of inserts.
     *
     * @return the per-statement update counts reported by the driver
     * @throws java.sql.BatchUpdateException when a statement in the batch fails
     */
    int[] batchInsert(Connection connection, List<Employee> chunk) throws SQLException;

    /**
     * Executes one JDBC batch (one chunk) that multiplies the salary of each listed employee.
     * The multiplication happens inside the database, so it cannot overwrite a concurrent change with a stale value.
     */
    int[] batchMultiplySalary(Connection connection, List<Long> employeeIds, BigDecimal multiplier) throws SQLException;
}
