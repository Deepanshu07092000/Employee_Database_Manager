package com.example.employeemanager.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.employeemanager.exception.DatabaseExceptionTranslator;
import com.example.employeemanager.exception.DuplicateEmployeeException;
import com.example.employeemanager.exception.TransactionException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class TransactionManagerTest {

    private DataSource dataSource;
    private Connection connection;
    private TransactionManager manager;

    @BeforeEach
    void setUp() throws SQLException {
        dataSource = mock(DataSource.class);
        connection = mock(Connection.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getAutoCommit()).thenReturn(true);
        when(connection.getTransactionIsolation()).thenReturn(Connection.TRANSACTION_READ_COMMITTED);
        manager = new TransactionManager(dataSource, new DatabaseExceptionTranslator());
    }

    @Test
    void commitsAndReturnsConnectionOnSuccess() throws SQLException {
        String result = manager.inTransaction("ok", c -> "done");

        assertEquals("done", result);
        InOrder order = inOrder(connection);
        order.verify(connection).setAutoCommit(false);
        order.verify(connection).commit();
        order.verify(connection).close();
        verify(connection, never()).rollback();
    }

    @Test
    void restoresAutoCommitAndIsolationAfterwards() throws SQLException {
        manager.inTransaction("iso", Connection.TRANSACTION_SERIALIZABLE, c -> null);

        verify(connection).setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
        verify(connection).setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED); // restored
        verify(connection).setAutoCommit(true); // restored
    }

    @Test
    void rollsBackAndTranslatesSqlException() throws SQLException {
        assertThrows(DuplicateEmployeeException.class, () -> manager.inTransaction("fail", c -> {
            throw new SQLException("duplicate email key", "23505");
        }));

        verify(connection).rollback();
        verify(connection, never()).commit();
        verify(connection).close();
    }

    @Test
    void rollsBackOnRuntimeExceptionAndRethrowsIt() throws SQLException {
        IllegalStateException boom = new IllegalStateException("boom");
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> manager.inTransaction("fail", c -> {
                    throw boom;
                }));
        assertEquals(boom, thrown);
        verify(connection).rollback();
        verify(connection, never()).commit();
    }

    @Test
    void commitFailureTriggersRollback() throws SQLException {
        org.mockito.Mockito.doThrow(new SQLException("could not serialize", "40001")).when(connection).commit();
        TransactionException ex = assertThrows(TransactionException.class, () -> manager.inTransaction("x", c -> null));
        assertEquals(true, ex.isRetryable());
        verify(connection).rollback();
    }

    @Test
    void retriesWholeTransactionOnSerializationFailure() {
        AtomicInteger attempts = new AtomicInteger();
        String result = manager.inTransactionWithRetry("retry", Connection.TRANSACTION_SERIALIZABLE, 3, c -> {
            if (attempts.incrementAndGet() < 3) {
                throw new SQLException("could not serialize access", "40001");
            }
            return "success";
        });
        assertEquals("success", result);
        assertEquals(3, attempts.get());
    }

    @Test
    void givesUpAfterMaxAttempts() {
        AtomicInteger attempts = new AtomicInteger();
        TransactionException ex = assertThrows(TransactionException.class,
                () -> manager.inTransactionWithRetry("retry", Connection.TRANSACTION_SERIALIZABLE, 2, c -> {
                    attempts.incrementAndGet();
                    throw new SQLException("deadlock", "40P01");
                }));
        assertEquals(2, attempts.get());
        assertEquals(false, ex.isRetryable());
    }

    @Test
    void doesNotRetryNonRetryableErrors() {
        AtomicInteger attempts = new AtomicInteger();
        assertThrows(DuplicateEmployeeException.class,
                () -> manager.inTransactionWithRetry("retry", Connection.TRANSACTION_SERIALIZABLE, 5, c -> {
                    attempts.incrementAndGet();
                    throw new SQLException("email duplicate", "23505");
                }));
        assertEquals(1, attempts.get());
    }

    @Test
    void connectionFailureIsTranslated() throws SQLException {
        when(dataSource.getConnection()).thenThrow(new SQLException("pool timeout", "08001"));
        RuntimeException ex = assertThrows(RuntimeException.class, () -> manager.read("read", c -> null));
        assertInstanceOf(com.example.employeemanager.exception.DatabaseOperationException.class, ex);
        verify(connection, never()).commit();
    }
}
