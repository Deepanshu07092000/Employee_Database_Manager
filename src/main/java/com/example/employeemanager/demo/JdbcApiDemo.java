package com.example.employeemanager.demo;

import com.example.employeemanager.config.AppConfig;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;

/** Demonstrations of basic JDBC API choices: DriverManager vs DataSource and executeQuery/executeUpdate/execute. */
public class JdbcApiDemo {

    private static final int ROUNDS = 5;
    private static final String DEMO_EMAIL = "execute.demo" + DemoData.DEMO_DOMAIN;

    private final DataSource dataSource;
    private final AppConfig config;
    private final PrintStream out;

    public JdbcApiDemo(DataSource dataSource, AppConfig config, PrintStream out) {
        this.dataSource = dataSource;
        this.config = config;
        this.out = out;
    }

    /** Times opening connections with {@link DriverManager} (new physical connection every time) against the pool. */
    public void driverManagerVersusDataSource() throws SQLException {
        long driverManagerNanos = 0;
        for (int i = 0; i < ROUNDS; i++) {
            long start = System.nanoTime();
            // DriverManager: every call performs TCP connect + authentication + server process start-up.
            try (Connection c = DriverManager.getConnection(config.jdbcUrl(), config.dbUser(), config.dbPassword())) {
                c.isValid(2);
            }
            driverManagerNanos += System.nanoTime() - start;
        }
        long dataSourceNanos = 0;
        for (int i = 0; i < ROUNDS; i++) {
            long start = System.nanoTime();
            // DataSource (HikariCP): reuses an already open connection from the pool.
            try (Connection c = dataSource.getConnection()) {
                c.isValid(2);
            }
            dataSourceNanos += System.nanoTime() - start;
        }
        out.printf("DriverManager.getConnection() x%d : %.2f ms on average%n", ROUNDS, driverManagerNanos / ROUNDS / 1e6);
        out.printf("DataSource (HikariCP)       x%d : %.2f ms on average%n", ROUNDS, dataSourceNanos / ROUNDS / 1e6);
        out.println();
        out.println("DriverManager : simple, creates a brand-new physical connection per call. Fine for tiny tools and scripts.");
        out.println("DataSource    : the standard abstraction for applications. It hides how connections are created and");
        out.println("                lets a pool (HikariCP) lend out long-lived connections, which is much faster under load.");
    }

    /** Shows executeQuery(), executeUpdate() and execute() on a temporary row. */
    public void executeMethods() throws SQLException {
        try (Connection c = dataSource.getConnection()) {
            try {
                int departmentId = firstDepartmentId(c);

                out.println("executeQuery()  -> always returns a ResultSet; use it for SELECT");
                try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM employee");
                     ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    out.println("   SELECT COUNT(*) FROM employee  => " + rs.getLong(1));
                }

                out.println("executeUpdate() -> returns the affected row count; use it for INSERT/UPDATE/DELETE");
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO employee (first_name, last_name, email, salary, department_id) VALUES (?, ?, ?, ?, ?)")) {
                    ps.setString(1, "Execute");
                    ps.setString(2, "Demo");
                    ps.setString(3, DEMO_EMAIL);
                    ps.setBigDecimal(4, new BigDecimal("1000.00"));
                    ps.setInt(5, departmentId);
                    out.println("   INSERT => rows affected: " + ps.executeUpdate());
                }

                out.println("execute()       -> returns true if the first result is a ResultSet, false if it is an update count;");
                out.println("                   use it when the statement type is not known in advance");
                runWithExecute(c, "SELECT employee_id, email FROM employee WHERE email = ?");
                runWithExecute(c, "UPDATE employee SET salary = 2000 WHERE email = ?");
                runWithExecute(c, "DELETE FROM employee WHERE email = ?");
            } finally {
                try (PreparedStatement cleanup = c.prepareStatement("DELETE FROM employee WHERE email = ?")) {
                    cleanup.setString(1, DEMO_EMAIL);
                    cleanup.executeUpdate();
                }
            }
        }
    }

    private void runWithExecute(Connection c, String sql) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, DEMO_EMAIL);
            boolean isResultSet = ps.execute();
            if (isResultSet) {
                try (ResultSet rs = ps.getResultSet()) {
                    int rows = 0;
                    while (rs.next()) {
                        rows++;
                    }
                    out.println("   execute() returned true  (ResultSet with " + rows + " row)   <= " + sql);
                }
            } else {
                out.println("   execute() returned false (update count " + ps.getUpdateCount() + ")        <= " + sql);
            }
        }
    }

    private static int firstDepartmentId(Connection c) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT MIN(department_id) FROM department");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }
}
