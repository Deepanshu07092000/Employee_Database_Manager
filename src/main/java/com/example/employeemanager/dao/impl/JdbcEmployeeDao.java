package com.example.employeemanager.dao.impl;

import com.example.employeemanager.dao.EmployeeDao;
import com.example.employeemanager.model.Employee;
import com.example.employeemanager.model.EmployeeSortColumn;
import com.example.employeemanager.model.SortDirection;
import java.math.BigDecimal;
import java.sql.BatchUpdateException;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Core JDBC implementation of {@link EmployeeDao}.
 *
 * <p>Rules followed in every method:
 * <ul>
 *   <li>all <em>values</em> are bound with {@code PreparedStatement} placeholders (SQL injection prevention);</li>
 *   <li>the only text ever concatenated into SQL is an allow-listed {@code ORDER BY} fragment taken from an enum;</li>
 *   <li>statements and result sets are closed with try-with-resources; the connection belongs to the caller.</li>
 * </ul>
 */
public class JdbcEmployeeDao implements EmployeeDao {

    private static final Logger log = LoggerFactory.getLogger(JdbcEmployeeDao.class);

    /** Shared SELECT list and JOIN; the department name is read in the same round trip. */
    private static final String SELECT_JOINED = """
            SELECT e.employee_id, e.first_name, e.last_name, e.email, e.salary,
                   e.department_id, d.department_name, e.joining_date, e.created_at, e.updated_at
              FROM employee e
              JOIN department d ON d.department_id = e.department_id
            """;

    private static final String INSERT_RETURNING = """
            INSERT INTO employee (first_name, last_name, email, salary, department_id, joining_date)
            VALUES (?, ?, ?, ?, ?, ?)
            RETURNING employee_id, created_at, updated_at
            """;

    private static final String INSERT_BATCH = """
            INSERT INTO employee (first_name, last_name, email, salary, department_id, joining_date)
            VALUES (?, ?, ?, ?, ?, ?)
            """;

    private static final String UPDATE = """
            UPDATE employee
               SET first_name = ?, last_name = ?, email = ?, salary = ?, updated_at = CURRENT_TIMESTAMP
             WHERE employee_id = ?
            """;

    private static final String MULTIPLY_SALARY = """
            UPDATE employee
               SET salary = ROUND(salary * ?, 2), updated_at = CURRENT_TIMESTAMP
             WHERE employee_id = ?
            """;

    @Override
    public Employee insert(Connection connection, Employee employee) throws SQLException {
        // INSERT ... RETURNING lets PostgreSQL send back the generated key in the same statement.
        try (PreparedStatement ps = connection.prepareStatement(INSERT_RETURNING)) {
            bindInsertParameters(ps, employee);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                Employee saved = new Employee(rs.getLong("employee_id"), employee.firstName(), employee.lastName(),
                        employee.email(), employee.salary(), employee.departmentId(), null, employee.joiningDate(),
                        rs.getObject("created_at", OffsetDateTime.class),
                        rs.getObject("updated_at", OffsetDateTime.class));
                log.debug("Inserted employee id={}", saved.employeeId());
                return saved;
            }
        }
    }

    @Override
    public Optional<Employee> findById(Connection connection, long employeeId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(SELECT_JOINED + " WHERE e.employee_id = ?")) {
            ps.setLong(1, employeeId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    @Override
    public List<Employee> findAll(Connection connection, EmployeeSortColumn sortColumn, SortDirection direction,
                                  int limit, int offset) throws SQLException {
        // Identifiers cannot be bound, so ORDER BY text comes from enums only. employee_id is a stable tie-breaker.
        String sql = SELECT_JOINED + orderBy(sortColumn, direction) + " LIMIT ? OFFSET ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, limit);
            ps.setInt(2, offset);
            return readEmployees(ps);
        }
    }

    @Override
    public List<Employee> findByDepartment(Connection connection, int departmentId, EmployeeSortColumn sortColumn,
                                           SortDirection direction, int limit, int offset) throws SQLException {
        String sql = SELECT_JOINED + " WHERE e.department_id = ? " + orderBy(sortColumn, direction) + " LIMIT ? OFFSET ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, departmentId);
            ps.setInt(2, limit);
            ps.setInt(3, offset);
            return readEmployees(ps);
        }
    }

    @Override
    public long count(Connection connection) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT COUNT(*) FROM employee");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getLong(1);
        }
    }

    @Override
    public long countByDepartment(Connection connection, int departmentId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT COUNT(*) FROM employee WHERE department_id = ?")) {
            ps.setInt(1, departmentId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    @Override
    public int update(Connection connection, Employee employee) throws SQLException {
        // executeUpdate(): used for INSERT/UPDATE/DELETE, returns the number of rows changed.
        try (PreparedStatement ps = connection.prepareStatement(UPDATE)) {
            ps.setString(1, employee.firstName());
            ps.setString(2, employee.lastName());
            ps.setString(3, employee.email());
            ps.setBigDecimal(4, employee.salary());
            ps.setLong(5, employee.employeeId());
            return ps.executeUpdate();
        }
    }

    @Override
    public int deleteById(Connection connection, long employeeId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("DELETE FROM employee WHERE employee_id = ?")) {
            ps.setLong(1, employeeId);
            return ps.executeUpdate();
        }
    }

    @Override
    public Optional<Integer> findDepartmentIdForUpdate(Connection connection, long employeeId) throws SQLException {
        // FOR UPDATE takes a row lock that is held until commit/rollback of the surrounding transaction.
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT department_id FROM employee WHERE employee_id = ? FOR UPDATE")) {
            ps.setLong(1, employeeId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(rs.getInt(1)) : Optional.empty();
            }
        }
    }

    @Override
    public int updateDepartment(Connection connection, long employeeId, int newDepartmentId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE employee SET department_id = ?, updated_at = CURRENT_TIMESTAMP WHERE employee_id = ?")) {
            ps.setInt(1, newDepartmentId);
            ps.setLong(2, employeeId);
            return ps.executeUpdate();
        }
    }

    @Override
    public List<Long> findIdsByDepartmentForUpdate(Connection connection, int departmentId) throws SQLException {
        return readIds(connection,
                "SELECT employee_id FROM employee WHERE department_id = ? ORDER BY employee_id FOR UPDATE", departmentId);
    }

    @Override
    public List<Long> findIds(Connection connection, Integer departmentId) throws SQLException {
        return departmentId == null
                ? readIds(connection, "SELECT employee_id FROM employee ORDER BY employee_id", null)
                : readIds(connection, "SELECT employee_id FROM employee WHERE department_id = ? ORDER BY employee_id", departmentId);
    }

    @Override
    public int[] batchInsert(Connection connection, List<Employee> chunk) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(INSERT_BATCH)) {
            for (Employee employee : chunk) {
                bindInsertParameters(ps, employee);
                ps.addBatch(); // queue the statement client-side; nothing is sent yet
            }
            try {
                return ps.executeBatch(); // send all queued statements together: far fewer network round trips
            } catch (BatchUpdateException e) {
                ps.clearBatch(); // discard anything still queued before the statement is closed
                throw e;
            }
        }
    }

    @Override
    public int[] batchMultiplySalary(Connection connection, List<Long> employeeIds, BigDecimal multiplier)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(MULTIPLY_SALARY)) {
            for (Long id : employeeIds) {
                ps.setBigDecimal(1, multiplier);
                ps.setLong(2, id);
                ps.addBatch();
            }
            try {
                return ps.executeBatch();
            } catch (BatchUpdateException e) {
                ps.clearBatch();
                throw e;
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void bindInsertParameters(PreparedStatement ps, Employee e) throws SQLException {
        ps.setString(1, e.firstName());
        ps.setString(2, e.lastName());
        ps.setString(3, e.email());
        ps.setBigDecimal(4, e.salary());
        ps.setInt(5, e.departmentId());
        ps.setDate(6, Date.valueOf(e.joiningDate()));
    }

    private static String orderBy(EmployeeSortColumn column, SortDirection direction) {
        return " ORDER BY " + column.sql() + " " + direction.sql() + ", e.employee_id ";
    }

    private static List<Employee> readEmployees(PreparedStatement ps) throws SQLException {
        List<Employee> result = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(map(rs));
            }
        }
        return result;
    }

    private static List<Long> readIds(Connection connection, String sql, Integer departmentId) throws SQLException {
        List<Long> ids = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            if (departmentId != null) {
                ps.setInt(1, departmentId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getLong(1));
                }
            }
        }
        return ids;
    }

    /** Maps the current row of the result set to an {@link Employee}. */
    private static Employee map(ResultSet rs) throws SQLException {
        return new Employee(
                rs.getLong("employee_id"),
                rs.getString("first_name"),
                rs.getString("last_name"),
                rs.getString("email"),
                rs.getBigDecimal("salary"),
                rs.getInt("department_id"),
                rs.getString("department_name"),
                rs.getObject("joining_date", LocalDate.class),
                rs.getObject("created_at", OffsetDateTime.class),
                rs.getObject("updated_at", OffsetDateTime.class));
    }
}
