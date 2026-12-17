package com.example.employeemanager.demo;

import com.example.employeemanager.dao.EmployeeDao;
import com.example.employeemanager.dao.EmployeeHistoryDao;
import com.example.employeemanager.exception.EmployeeManagerException;
import com.example.employeemanager.jdbc.IsolationLevels;
import com.example.employeemanager.jdbc.TransactionManager;
import com.example.employeemanager.model.Employee;
import com.example.employeemanager.model.EmployeeHistory;
import com.example.employeemanager.service.EmployeeService;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import javax.sql.DataSource;

/**
 * Hands-on demonstrations of manual JDBC transaction management: commit, rollback, savepoints and the
 * all-or-nothing department transfer. Every demo creates temporary rows and removes them afterwards.
 */
public class TransactionManagementDemo {

    private static final String PREFIX = "tx.demo";

    private final TransactionManager transactions;
    private final DataSource dataSource;
    private final EmployeeService employeeService;
    private final EmployeeDao employeeDao;
    private final EmployeeHistoryDao historyDao;
    private final DemoData data;
    private final PrintStream out;

    TransactionManagementDemo(TransactionManager transactions, DataSource dataSource, EmployeeService employeeService,
                              EmployeeDao employeeDao, EmployeeHistoryDao historyDao, DemoData data, PrintStream out) {
        this.transactions = transactions;
        this.dataSource = dataSource;
        this.employeeService = employeeService;
        this.employeeDao = employeeDao;
        this.historyDao = historyDao;
        this.data = data;
        this.out = out;
    }

    /** setAutoCommit(false), rollback() and commit() on a plain connection. */
    public void commitAndRollback() {
        data.deleteByPrefix(PREFIX);
        try (Connection c = dataSource.getConnection()) {
            out.println("Auto-commit on a fresh pooled connection : " + c.getAutoCommit());
            out.println("Isolation level                          : " + IsolationLevels.name(c.getTransactionIsolation()));
            c.setAutoCommit(false); // from now on statements are grouped into a transaction
            out.println("After setAutoCommit(false)               : " + c.getAutoCommit());

            insertDemoRow(c, PREFIX + ".rollback");
            out.println("Inserted row inside the transaction; visible to this connection: " + exists(c, PREFIX + ".rollback"));
            c.rollback();
            out.println("rollback() called; row still exists: " + exists(c, PREFIX + ".rollback") + "   (the insert was undone)");

            insertDemoRow(c, PREFIX + ".commit");
            c.commit();
            out.println("commit() called;   row exists      : " + exists(c, PREFIX + ".commit") + "   (the insert is permanent)");
            c.setAutoCommit(true);
        } catch (SQLException e) {
            throw transactions.translate("commitAndRollbackDemo", e);
        } finally {
            data.deleteByPrefix(PREFIX);
        }
        out.println("Demo rows removed.");
    }

    /** The department transfer succeeds: employee row and history row are committed together. */
    public void successfulTransfer() {
        int[] dept = data.twoDepartmentIds();
        long id = data.createEmployee(PREFIX + ".ok", "Transfer", dept[0], new BigDecimal("55000.00"));
        try {
            out.println("Created demo employee " + id + " in department " + dept[0]);
            Employee moved = employeeService.transferEmployee(id, dept[1], "Demo: successful transfer");
            out.println("Transfer committed. Employee is now in department " + moved.departmentId());
            for (EmployeeHistory h : employeeService.getHistory(id)) {
                out.println("History row: " + h.oldDepartmentId() + " -> " + h.newDepartmentId() + " (" + h.remarks() + ")");
            }
            out.println("Both writes (UPDATE employee + INSERT employee_history) were committed in ONE transaction.");
        } finally {
            data.deleteByPrefix(PREFIX);
        }
    }

    /** The second step fails, so the first step is rolled back as well. */
    public void failedTransferRollsBack() {
        int[] dept = data.twoDepartmentIds();
        long id = data.createEmployee(PREFIX + ".fail", "Rollback", dept[0], new BigDecimal("55000.00"));
        try {
            out.println("Created demo employee " + id + " in department " + dept[0]);
            try {
                transactions.inTransaction("deliberately failing transfer", c -> {
                    employeeDao.updateDepartment(c, id, dept[1]);
                    out.println("Step 1 OK: UPDATE employee moved the row to department " + dept[1] + " (still uncommitted)");
                    out.println("Step 2: INSERT employee_history with a non-existent department (999999) ...");
                    historyDao.insert(c, EmployeeHistory.create(id, dept[0], 999_999, "Demo: this insert must fail"));
                    return null;
                });
            } catch (EmployeeManagerException e) {
                out.println("Step 2 FAILED -> " + e.getClass().getSimpleName() + ": " + e.getMessage());
                out.println("The TransactionManager called rollback() on the shared connection.");
            }
            Employee after = employeeService.findById(id);
            out.println("Employee department after the failure: " + after.departmentId()
                    + (after.departmentId() == dept[0] ? "  (unchanged: step 1 was rolled back too)" : "  (UNEXPECTED)"));
            out.println("History rows: " + employeeService.getHistory(id).size());
        } finally {
            data.deleteByPrefix(PREFIX);
        }
    }

    /** Partial rollback with a savepoint: only the failed step is undone, the earlier work is kept. */
    public void savepoints() {
        data.deleteByPrefix(PREFIX);
        try {
            transactions.inTransaction("savepoint demo", c -> {
                insertDemoRow(c, PREFIX + ".sp1");
                out.println("Inserted " + PREFIX + ".sp1");
                Savepoint savepoint = c.setSavepoint("after_first_insert");
                out.println("setSavepoint('after_first_insert')");
                try {
                    insertDemoRow(c, PREFIX + ".sp1"); // same e-mail again => unique violation
                } catch (SQLException expected) {
                    out.println("Second insert failed (SQLState " + expected.getSQLState() + "): duplicate e-mail");
                    out.println("PostgreSQL has now marked the whole transaction as aborted.");
                    c.rollback(savepoint); // undo only the work after the savepoint; the transaction is usable again
                    out.println("rollback(savepoint): transaction is usable again, the first insert is kept");
                }
                insertDemoRow(c, PREFIX + ".sp2");
                out.println("Inserted " + PREFIX + ".sp2 after recovering");
                return null;
            });
            out.println("Committed. Rows that exist now: sp1=" + existsRead(PREFIX + ".sp1")
                    + ", sp2=" + existsRead(PREFIX + ".sp2"));
            out.println("Without the savepoint the failed insert would have forced a full rollback and lost sp1 as well.");
        } finally {
            data.deleteByPrefix(PREFIX);
        }
    }

    // ------------------------------------------------------------------ helpers

    private void insertDemoRow(Connection c, String localPart) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO employee (first_name, last_name, email, salary, department_id) "
                        + "VALUES ('Tx', 'Demo', ?, 1000, (SELECT MIN(department_id) FROM department))")) {
            ps.setString(1, localPart + DemoData.DEMO_DOMAIN);
            ps.executeUpdate();
        }
    }

    private boolean exists(Connection c, String localPart) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM employee WHERE email = ?")) {
            ps.setString(1, localPart + DemoData.DEMO_DOMAIN);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private boolean existsRead(String localPart) {
        return transactions.read("demoExists", c -> exists(c, localPart));
    }
}
