package com.example.employeemanager.demo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.employeemanager.config.PoolInfo;
import com.example.employeemanager.metadata.DatabaseMetadataService;
import com.example.employeemanager.support.IntegrationTestBase;
import com.example.employeemanager.support.TestServices;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Runs each demonstration against real PostgreSQL and asserts on its output. This verifies the actual PostgreSQL
 * behaviour the demos explain (isolation anomalies, serialization failures, savepoints, SQL injection).
 */
class DemoIntegrationTest extends IntegrationTestBase {

    private TestServices s;
    private ByteArrayOutputStream buffer;
    private PrintStream out;
    private DemoSuite demos;

    @BeforeEach
    void wire() {
        s = TestServices.create(dataSource());
        buffer = new ByteArrayOutputStream();
        out = new PrintStream(buffer, true, StandardCharsets.UTF_8);
        demos = s.demos(config(), out);
    }

    private String output() {
        return buffer.toString(StandardCharsets.UTF_8);
    }

    private void assertNoDemoRowsLeft() {
        assertEquals(0, s.employees.countAll(), "demos must clean up after themselves");
    }

    @Test
    void readCommittedShowsNonRepeatableRead() {
        demos.isolation().readCommitted();
        assertTrue(output().contains("non-repeatable read"), output());
        assertNoDemoRowsLeft();
    }

    @Test
    void repeatableReadKeepsSnapshotAndFailsWithSerializationError() {
        demos.isolation().repeatableRead();
        String text = output();
        assertTrue(text.contains("repeatable read"), text);
        assertTrue(text.contains("SQLState 40001"), text);
        assertTrue(text.contains("[retry]"), text);
        assertNoDemoRowsLeft();
    }

    @Test
    void writeSkewHappensUnderRepeatableReadButNotUnderSerializable() {
        demos.isolation().writeSkew();
        String text = output();
        int serializableStart = text.indexOf("--- Run 2: SERIALIZABLE ---");
        String repeatableReadPart = text.substring(0, serializableStart);
        String serializablePart = text.substring(serializableStart);

        assertTrue(repeatableReadPart.contains("RULE VIOLATED"), text);
        assertFalse(serializablePart.contains("RULE VIOLATED"), text);
        assertTrue(serializablePart.contains("FAILED with SQLState 40001"), text);
        assertTrue(serializablePart.contains("rule holds"), text);
        assertNoDemoRowsLeft();
    }

    @Test
    void isolationLevelsAreReported() {
        demos.isolation().showIsolationLevels();
        assertTrue(output().contains("getTransactionIsolation() = SERIALIZABLE"), output());
    }

    @Test
    void failedTransferDemoRollsBackBothWrites() {
        demos.transactions().failedTransferRollsBack();
        assertTrue(output().contains("unchanged: step 1 was rolled back too"), output());
        assertNoDemoRowsLeft();
    }

    @Test
    void successfulTransferAndCommitRollbackDemosWork() {
        demos.transactions().successfulTransfer();
        demos.transactions().commitAndRollback();
        String text = output();
        assertTrue(text.contains("Transfer committed"), text);
        assertTrue(text.contains("(the insert was undone)"), text);
        assertTrue(text.contains("(the insert is permanent)"), text);
        assertNoDemoRowsLeft();
    }

    @Test
    void savepointKeepsWorkBeforeTheFailure() {
        demos.transactions().savepoints();
        assertTrue(output().contains("sp1=true, sp2=true"), output());
        assertNoDemoRowsLeft();
    }

    @Test
    void sqlInjectionPayloadLeaksRowsOnlyWithStringConcatenation() throws SQLException {
        demos.sqlInjection().run();
        String text = output();
        assertTrue(text.contains("Rows returned: 8   <-- the WHERE clause became always true"), text);
        assertTrue(text.contains("Rows returned: 0   <-- the payload is just a department name"), text);
        assertTrue(text.contains("rejected"), text);
        // The table must still exist after the demo.
        assertEquals(0, s.employees.countAll());
    }

    @Test
    void executeMethodsAndDriverManagerDemosRun() throws SQLException {
        demos.jdbcApi().executeMethods();
        demos.jdbcApi().driverManagerVersusDataSource();
        String text = output();
        assertTrue(text.contains("execute() returned true"), text);
        assertTrue(text.contains("execute() returned false"), text);
        assertTrue(text.contains("DriverManager.getConnection()"), text);
        assertNoDemoRowsLeft();
    }

    @Test
    void poolStatisticsReflectBorrowedConnections() throws SQLException {
        PoolInfo before = PoolInfo.of(dataSource());
        try (Connection c = dataSource().getConnection()) {
            assertEquals(before.active() + 1, PoolInfo.of(dataSource()).active());
        }
        assertEquals(before.active(), PoolInfo.of(dataSource()).active(), "close() returns the connection to the pool");
        demos.pool().borrowAndReturn();
        assertTrue(output().contains("After close() on all 3"), output());
    }

    @Test
    void metadataDemosDescribeTheSchema() {
        DatabaseMetadataService metadata = new DatabaseMetadataService(s.transactions, out);
        metadata.printDatabaseInfo();
        metadata.printTableDetails("employee");
        metadata.printResultSetMetadata("department");
        String text = output();
        assertTrue(text.contains("PostgreSQL"), text);
        assertTrue(text.contains("pk_employee"), text);
        assertTrue(text.contains("fk_employee_department"), text);
        assertTrue(text.contains("uq_employee_email"), text);
        assertTrue(text.contains("Column count: 4"), text);
    }

    @Test
    void metadataRejectsUnknownTableNames() {
        DatabaseMetadataService metadata = new DatabaseMetadataService(s.transactions, out);
        org.junit.jupiter.api.Assertions.assertThrows(com.example.employeemanager.exception.InvalidEmployeeDataException.class,
                () -> metadata.printResultSetMetadata("employee; DROP TABLE employee"));
    }
}
