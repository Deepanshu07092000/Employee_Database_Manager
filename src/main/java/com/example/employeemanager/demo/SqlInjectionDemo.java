package com.example.employeemanager.demo;

import com.example.employeemanager.exception.InvalidEmployeeDataException;
import com.example.employeemanager.model.EmployeeSortColumn;
import java.io.PrintStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;

/**
 * Demonstrates why {@code PreparedStatement} prevents SQL injection.
 *
 * <p>Only harmless SELECT statements are executed. The destructive payload is displayed but never run.
 */
public class SqlInjectionDemo {

    private static final String PAYLOAD = "' OR '1'='1";
    private static final String DESTRUCTIVE_PAYLOAD = "x'; DROP TABLE employee; --";

    private final DataSource dataSource;
    private final PrintStream out;

    public SqlInjectionDemo(DataSource dataSource, PrintStream out) {
        this.dataSource = dataSource;
        this.out = out;
    }

    /** Runs the vulnerable query and the safe query with the same malicious input. */
    public void run() throws SQLException {
        out.println("Scenario: look up a department by name. An attacker types:  " + PAYLOAD);
        out.println();
        try (Connection c = dataSource.getConnection()) {
            vulnerableLookup(c);
            out.println();
            safeLookup(c);
        }
        out.println();
        out.println("What a destructive payload would have done to the vulnerable query:");
        out.println("  input : " + DESTRUCTIVE_PAYLOAD);
        out.println("  SQL   : " + vulnerableSql(DESTRUCTIVE_PAYLOAD));
        out.println("  -> the text after the quote becomes a second statement. It is NOT executed in this demo.");
        out.println();
        sortInjection();
    }

    private void vulnerableLookup(Connection c) throws SQLException {
        String sql = vulnerableSql(PAYLOAD);
        out.println("[VULNERABLE] string concatenation");
        out.println("  SQL sent to the database: " + sql);
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            int rows = 0;
            while (rs.next()) {
                rows++;
            }
            out.println("  Rows returned: " + rows + "   <-- the WHERE clause became always true; every row leaked");
        }
    }

    private void safeLookup(Connection c) throws SQLException {
        String sql = "SELECT department_id, department_name FROM department WHERE department_name = ?";
        out.println("[SAFE] PreparedStatement with a bound parameter");
        out.println("  SQL sent to the database: " + sql);
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, PAYLOAD); // the whole input is data: it is compared as one literal string
            try (ResultSet rs = ps.executeQuery()) {
                int rows = 0;
                while (rs.next()) {
                    rows++;
                }
                out.println("  Rows returned: " + rows + "   <-- the payload is just a department name that does not exist");
            }
        }
        out.println("  The SQL text and the parameter travel separately, so input can never change the structure of the query.");
    }

    private void sortInjection() {
        String attack = "salary; DROP TABLE employee";
        out.println("Identifiers (such as the ORDER BY column) cannot be bound as parameters, so they use an allow-list.");
        out.println("  input : " + attack);
        try {
            EmployeeSortColumn.fromInput(attack);
        } catch (InvalidEmployeeDataException e) {
            out.println("  result: rejected -> " + e.getMessage());
        }
    }

    private static String vulnerableSql(String input) {
        return "SELECT department_id, department_name FROM department WHERE department_name = '" + input + "'";
    }
}
