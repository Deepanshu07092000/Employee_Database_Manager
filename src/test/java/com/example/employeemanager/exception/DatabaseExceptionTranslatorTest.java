package com.example.employeemanager.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import org.junit.jupiter.api.Test;

class DatabaseExceptionTranslatorTest {

    private final DatabaseExceptionTranslator translator = new DatabaseExceptionTranslator();

    @Test
    void uniqueViolationOnEmailBecomesDuplicateEmployee() {
        SQLException cause = new SQLException(
                "ERROR: duplicate key value violates unique constraint \"uq_employee_email\"", "23505");
        RuntimeException result = translator.translate("addEmployee", cause);
        assertInstanceOf(DuplicateEmployeeException.class, result);
        assertSame(cause, result.getCause(), "the original SQLException must be preserved");
    }

    @Test
    void uniqueViolationOnOtherConstraintIsGenericDatabaseError() {
        SQLException cause = new SQLException("duplicate key value violates unique constraint \"uq_department_name\"", "23505");
        RuntimeException result = translator.translate("x", cause);
        assertInstanceOf(DatabaseOperationException.class, result);
        assertEquals("23505", ((DatabaseOperationException) result).getSqlState());
    }

    @Test
    void foreignKeyViolationBecomesInvalidData() {
        SQLException cause = new SQLException("violates foreign key constraint", "23503");
        RuntimeException result = translator.translate("x", cause);
        assertInstanceOf(InvalidEmployeeDataException.class, result);
        assertSame(cause, result.getCause());
    }

    @Test
    void checkAndNotNullViolationsBecomeInvalidData() {
        assertInstanceOf(InvalidEmployeeDataException.class, translator.translate("x", new SQLException("check", "23514")));
        assertInstanceOf(InvalidEmployeeDataException.class, translator.translate("x", new SQLException("null", "23502")));
    }

    @Test
    void serializationFailureAndDeadlockAreRetryableTransactionExceptions() {
        for (String state : new String[] {"40001", "40P01"}) {
            SQLException cause = new SQLException("conflict", state);
            RuntimeException result = translator.translate("tx", cause);
            TransactionException tx = assertInstanceOf(TransactionException.class, result);
            assertTrue(tx.isRetryable());
            assertTrue(DatabaseExceptionTranslator.isRetryable(cause));
        }
    }

    @Test
    void unknownStateBecomesDatabaseOperationException() {
        SQLException cause = new SQLException("boom", "XX000");
        RuntimeException result = translator.translate("op", cause);
        DatabaseOperationException ex = assertInstanceOf(DatabaseOperationException.class, result);
        assertEquals("XX000", ex.getSqlState());
        assertSame(cause, ex.getCause());
        assertFalse(DatabaseExceptionTranslator.isRetryable(cause));
    }

    @Test
    void missingSqlStateIsHandled() {
        RuntimeException result = translator.translate("op", new SQLException("no state"));
        assertInstanceOf(DatabaseOperationException.class, result);
    }
}
