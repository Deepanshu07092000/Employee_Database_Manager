package com.example.employeemanager.demo;

import com.example.employeemanager.exception.DatabaseExceptionTranslator;
import com.example.employeemanager.jdbc.IsolationLevels;
import com.example.employeemanager.jdbc.TransactionManager;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;

/**
 * Practical demonstration of PostgreSQL transaction isolation using <b>two connections (A and B)</b> that are
 * interleaved step by step from a single thread. Interleaving by hand makes the behaviour deterministic and easy to follow.
 *
 * <p>Key PostgreSQL facts shown here:
 * <ul>
 *   <li>READ COMMITTED (default): every statement sees data committed before <em>that statement</em> started.
 *       The same SELECT can return different values inside one transaction (non-repeatable read).</li>
 *   <li>REPEATABLE READ: the transaction works on a snapshot taken at its first statement. Reads are stable, and
 *       updating a row that someone else changed since the snapshot fails with SQLState 40001.</li>
 *   <li>SERIALIZABLE: like REPEATABLE READ plus detection of dangerous read/write patterns (write skew) that the
 *       other levels allow. The loser fails with SQLState 40001 and <b>must be retried from the beginning</b>.</li>
 *   <li>READ UNCOMMITTED does not exist in PostgreSQL: it behaves as READ COMMITTED, so dirty reads never happen.</li>
 * </ul>
 */
public class TransactionIsolationDemo {

    private static final String PREFIX = "iso.demo";
    private static final String ALL_DEMO_ROWS = PREFIX + "%" + DemoData.DEMO_DOMAIN;

    private final TransactionManager transactions;
    private final DataSource dataSource;
    private final DemoData data;
    private final PrintStream out;

    TransactionIsolationDemo(TransactionManager transactions, DataSource dataSource, DemoData data, PrintStream out) {
        this.transactions = transactions;
        this.dataSource = dataSource;
        this.data = data;
        this.out = out;
    }

    /** setTransactionIsolation() / getTransactionIsolation() for each level. */
    public void showIsolationLevels() {
        try (Connection c = dataSource.getConnection()) {
            int original = c.getTransactionIsolation();
            out.println("Default isolation level of this connection: " + IsolationLevels.name(original));
            int[] levels = {Connection.TRANSACTION_READ_COMMITTED, Connection.TRANSACTION_REPEATABLE_READ,
                    Connection.TRANSACTION_SERIALIZABLE};
            for (int level : levels) {
                c.setTransactionIsolation(level);
                out.println("setTransactionIsolation(" + IsolationLevels.name(level) + ")  ->  getTransactionIsolation() = "
                        + IsolationLevels.name(c.getTransactionIsolation()));
            }
            c.setTransactionIsolation(Connection.TRANSACTION_READ_UNCOMMITTED);
            out.println("setTransactionIsolation(READ_UNCOMMITTED) ->  PostgreSQL runs it as READ COMMITTED (dirty reads are impossible)");
            c.setTransactionIsolation(original);
        } catch (SQLException e) {
            throw transactions.translate("showIsolationLevels", e);
        }
    }

    /** READ COMMITTED: B's committed change becomes visible to A's second read. */
    public void readCommitted() {
        try {
            int[] dept = data.twoDepartmentIds();
            long id = data.createEmployee(PREFIX + ".1", "Iso", dept[0], new BigDecimal("50000.00"));
            Connection a = open("A", Connection.TRANSACTION_READ_COMMITTED);
            Connection b = open("B", Connection.TRANSACTION_READ_COMMITTED);
            try {
                BigDecimal first = salary(a, id);
                out.println("  [A] SELECT salary  -> " + first);
                update(b, id, first.add(new BigDecimal("1000")));
                b.commit();
                out.println("  [B] UPDATE salary +1000 and COMMIT");
                BigDecimal second = salary(a, id);
                out.println("  [A] SELECT salary again (same transaction) -> " + second);
                out.println(second.compareTo(first) != 0
                        ? "  RESULT: A saw the change -> non-repeatable read. This is allowed in READ COMMITTED."
                        : "  RESULT: unexpected, values are identical");
                a.commit();
            } finally {
                release(a);
                release(b);
            }
        } catch (SQLException e) {
            throw transactions.translate("readCommittedDemo", e);
        } finally {
            data.deleteByPrefix(PREFIX);
        }
    }

    /** REPEATABLE READ: A keeps its snapshot, and a conflicting update fails with 40001, then succeeds on retry. */
    public void repeatableRead() {
        try {
            int[] dept = data.twoDepartmentIds();
            long id = data.createEmployee(PREFIX + ".1", "Iso", dept[0], new BigDecimal("50000.00"));
            Connection a = open("A", Connection.TRANSACTION_REPEATABLE_READ);
            Connection b = open("B", Connection.TRANSACTION_REPEATABLE_READ);
            try {
                BigDecimal first = salary(a, id);
                out.println("  [A] SELECT salary  -> " + first + "   (A's snapshot is taken now)");
                update(b, id, first.add(new BigDecimal("1000")));
                b.commit();
                out.println("  [B] UPDATE salary +1000 and COMMIT");
                BigDecimal second = salary(a, id);
                out.println("  [A] SELECT salary again -> " + second
                        + (second.compareTo(first) == 0 ? "   (unchanged: repeatable read)" : "   (UNEXPECTED)"));
                try {
                    update(a, id, first.add(new BigDecimal("500")));
                    a.commit();
                    out.println("  [A] UPDATE succeeded (unexpected)");
                } catch (SQLException e) {
                    out.println("  [A] UPDATE the row B already changed -> FAILED, SQLState " + e.getSQLState()
                            + " (serialization failure)");
                    out.println("      " + firstLine(e));
                    a.rollback();
                }
            } finally {
                release(a);
                release(b);
            }
            out.println("  RETRY: the whole transaction is run again from the start with a fresh snapshot ...");
            transactions.inTransactionWithRetry("repeatable read retry", Connection.TRANSACTION_REPEATABLE_READ, 3, c -> {
                BigDecimal current = salary(c, id);
                update(c, id, current.add(new BigDecimal("500")));
                out.println("  [retry] read " + current + ", wrote " + current.add(new BigDecimal("500")) + " -> committed");
                return null;
            });
        } catch (SQLException e) {
            throw transactions.translate("repeatableReadDemo", e);
        } finally {
            data.deleteByPrefix(PREFIX);
        }
    }

    /** Write skew: allowed by REPEATABLE READ, prevented by SERIALIZABLE. */
    public void writeSkew() {
        out.println("Rule of the business: the total salary of the two demo employees must stay >= 100.");
        out.println("Both start at 100 (total 200). Each transaction checks the rule, then lowers ITS OWN row to 10.");
        out.println();
        out.println("--- Run 1: REPEATABLE READ ---");
        runWriteSkew(Connection.TRANSACTION_REPEATABLE_READ);
        out.println();
        out.println("--- Run 2: SERIALIZABLE ---");
        runWriteSkew(Connection.TRANSACTION_SERIALIZABLE);
    }

    /** Runs every isolation demonstration. */
    public void runAll() {
        showIsolationLevels();
        out.println();
        out.println("=== READ COMMITTED ===");
        readCommitted();
        out.println();
        out.println("=== REPEATABLE READ ===");
        repeatableRead();
        out.println();
        out.println("=== SERIALIZABLE vs write skew ===");
        writeSkew();
    }

    // ------------------------------------------------------------------ write skew

    private void runWriteSkew(int isolation) {
        try {
            int[] dept = data.twoDepartmentIds();
            data.deleteByPrefix(PREFIX);
            long rowA = data.createEmployee(PREFIX + ".1", "SkewA", dept[0], new BigDecimal("100.00"));
            long rowB = data.createEmployee(PREFIX + ".2", "SkewB", dept[0], new BigDecimal("100.00"));
            Connection a = open("A", isolation);
            Connection b = open("B", isolation);
            boolean aOk;
            boolean bOk;
            try {
                out.println("  [A] total salary seen: " + total(a) + "  -> rule allows lowering my row");
                out.println("  [B] total salary seen: " + total(b) + "  -> rule allows lowering my row");
                aOk = lowerAndCommit("A", a, rowA);
                bOk = lowerAndCommit("B", b, rowB);
            } finally {
                release(a);
                release(b);
            }
            BigDecimal finalTotal = transactions.read("totalAfterSkew", c -> total(c));
            out.println("  Final total salary: " + finalTotal
                    + (finalTotal.compareTo(new BigDecimal("100")) < 0 ? "   <-- RULE VIOLATED (write skew went undetected)" : "   rule holds"));
            if (!aOk || !bOk) {
                out.println("  RETRY of the failed transaction (it re-checks the rule against the new data):");
                boolean lowered = transactions.inTransactionWithRetry("retry after serialization failure",
                        Connection.TRANSACTION_SERIALIZABLE, 3, c -> {
                            BigDecimal total = total(c);
                            if (total.subtract(new BigDecimal("90")).compareTo(new BigDecimal("100")) >= 0) {
                                update(c, aOk ? rowB : rowA, new BigDecimal("10.00"));
                                return true;
                            }
                            return false;
                        });
                out.println("  [retry] total was seen as " + transactions.read("total", c -> total(c))
                        + "; the retried transaction " + (lowered ? "lowered its row" : "refused to lower its row, because the rule would break"));
                out.println("  Final total salary: " + transactions.read("total", c -> total(c)) + "   rule holds");
            }
        } catch (SQLException e) {
            throw transactions.translate("writeSkewDemo", e);
        } finally {
            data.deleteByPrefix(PREFIX);
        }
    }

    /** @return {@code true} if the transaction committed, {@code false} if it hit a serialization failure */
    private boolean lowerAndCommit(String name, Connection c, long id) throws SQLException {
        try {
            update(c, id, new BigDecimal("10.00"));
            c.commit();
            out.println("  [" + name + "] lowered its row to 10 and COMMITTED");
            return true;
        } catch (SQLException e) {
            if (DatabaseExceptionTranslator.isRetryable(e)) {
                out.println("  [" + name + "] FAILED with SQLState " + e.getSQLState() + " (serialization failure): " + firstLine(e));
                c.rollback();
                return false;
            }
            throw e;
        }
    }

    // ------------------------------------------------------------------ small JDBC helpers

    private Connection open(String name, int isolation) throws SQLException {
        Connection c = dataSource.getConnection();
        c.setAutoCommit(false);
        c.setTransactionIsolation(isolation);
        out.println("  [" + name + "] connection opened, autoCommit=false, isolation=" + IsolationLevels.name(c.getTransactionIsolation()));
        return c;
    }

    /** Ends any open transaction, restores the pool defaults and returns the connection to the pool. */
    private void release(Connection c) {
        try {
            c.rollback();
            c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            c.setAutoCommit(true);
        } catch (SQLException ignored) {
            // The pool also resets these settings when the connection is returned.
        }
        try {
            c.close();
        } catch (SQLException ignored) {
            // nothing more can be done
        }
    }

    private BigDecimal salary(Connection c, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT salary FROM employee WHERE employee_id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getBigDecimal(1);
            }
        }
    }

    private void update(Connection c, long id, BigDecimal salary) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE employee SET salary = ? WHERE employee_id = ?")) {
            ps.setBigDecimal(1, salary);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    private BigDecimal total(Connection c) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT COALESCE(SUM(salary), 0) FROM employee WHERE email LIKE ?")) {
            ps.setString(1, ALL_DEMO_ROWS);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getBigDecimal(1);
            }
        }
    }

    private static String firstLine(SQLException e) {
        return e.getMessage() == null ? "" : e.getMessage().lines().findFirst().orElse("");
    }
}
