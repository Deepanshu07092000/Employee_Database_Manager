package com.example.employeemanager.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.example.employeemanager.dao.DepartmentDao;
import com.example.employeemanager.dao.EmployeeDao;
import com.example.employeemanager.dao.EmployeeHistoryDao;
import com.example.employeemanager.exception.DuplicateEmployeeException;
import com.example.employeemanager.exception.EmployeeNotFoundException;
import com.example.employeemanager.exception.InvalidEmployeeDataException;
import com.example.employeemanager.exception.DatabaseExceptionTranslator;
import com.example.employeemanager.jdbc.TransactionManager;
import com.example.employeemanager.model.Employee;
import com.example.employeemanager.model.EmployeeHistory;
import com.example.employeemanager.service.impl.EmployeeServiceImpl;
import com.example.employeemanager.util.EmployeeValidator;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Optional;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Service-layer logic tested with mocked DAOs and a mocked JDBC connection: no database required. */
class EmployeeServiceImplTest {

    private DataSource dataSource;
    private Connection connection;
    private EmployeeDao employeeDao;
    private DepartmentDao departmentDao;
    private EmployeeHistoryDao historyDao;
    private EmployeeServiceImpl service;

    @BeforeEach
    void setUp() throws SQLException {
        dataSource = mock(DataSource.class);
        connection = mock(Connection.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getAutoCommit()).thenReturn(true);
        employeeDao = mock(EmployeeDao.class);
        departmentDao = mock(DepartmentDao.class);
        historyDao = mock(EmployeeHistoryDao.class);
        TransactionManager transactions = new TransactionManager(dataSource, new DatabaseExceptionTranslator());
        service = new EmployeeServiceImpl(transactions, employeeDao, departmentDao, historyDao,
                new EmployeeValidator(), new BatchProcessor(transactions));
    }

    private static Employee employee(String email) {
        return Employee.create("Asha", "Rao", email, new BigDecimal("1000.00"), 1, LocalDate.now());
    }

    @Test
    void invalidEmployeeIsRejectedBeforeTouchingTheDatabase() {
        Employee bad = Employee.create("", "Rao", "bad", new BigDecimal("-1"), 1, LocalDate.now());
        assertThrows(InvalidEmployeeDataException.class, () -> service.addEmployee(bad));
        verifyNoMoreInteractions(dataSource); // no connection was even requested
    }

    @Test
    void addEmployeeNormalizesEmailAndCommits() throws SQLException {
        Employee saved = employee("asha@example.com").withEmployeeId(7L);
        when(employeeDao.insert(any(), any())).thenReturn(saved);
        when(employeeDao.findById(any(), eq(7L))).thenReturn(Optional.of(saved));

        Employee result = service.addEmployee(employee("  ASHA@Example.COM "));

        assertEquals(7L, result.employeeId());
        org.mockito.ArgumentCaptor<Employee> captor = org.mockito.ArgumentCaptor.forClass(Employee.class);
        verify(employeeDao).insert(eq(connection), captor.capture());
        assertEquals("asha@example.com", captor.getValue().email());
        verify(connection).commit();
    }

    @Test
    void duplicateEmailIsTranslatedAndRolledBack() throws SQLException {
        when(employeeDao.insert(any(), any())).thenThrow(
                new SQLException("duplicate key value violates unique constraint \"uq_employee_email\"", "23505"));

        assertThrows(DuplicateEmployeeException.class, () -> service.addEmployee(employee("a@b.com")));
        verify(connection).rollback();
        verify(connection, never()).commit();
    }

    @Test
    void findByIdThrowsWhenMissing() throws SQLException {
        when(employeeDao.findById(any(), anyLong())).thenReturn(Optional.empty());
        EmployeeNotFoundException ex = assertThrows(EmployeeNotFoundException.class, () -> service.findById(99));
        assertEquals(99, ex.getEmployeeId());
    }

    @Test
    void updateAndDeleteThrowWhenMissing() throws SQLException {
        when(employeeDao.update(any(), any())).thenReturn(0);
        when(employeeDao.deleteById(any(), anyLong())).thenReturn(0);
        assertThrows(EmployeeNotFoundException.class, () -> service.updateEmployee(employee("a@b.com").withEmployeeId(5L)));
        assertThrows(EmployeeNotFoundException.class, () -> service.deleteEmployee(5));
        verify(connection, never()).commit();
    }

    @Test
    void transferUsesOneConnectionForBothWritesAndCommits() throws SQLException {
        when(employeeDao.findDepartmentIdForUpdate(any(), eq(5L))).thenReturn(Optional.of(1));
        when(employeeDao.updateDepartment(any(), eq(5L), eq(2))).thenReturn(1);
        when(employeeDao.findById(any(), eq(5L))).thenReturn(Optional.of(employee("a@b.com").withEmployeeId(5L)));

        service.transferEmployee(5, 2, "moving");

        verify(employeeDao).updateDepartment(eq(connection), eq(5L), eq(2));
        verify(historyDao).insert(eq(connection), any(EmployeeHistory.class)); // SAME connection object
        verify(connection).commit();
        verify(connection, never()).rollback();
        verify(dataSource).getConnection(); // exactly one connection borrowed for the whole transfer
    }

    @Test
    void transferRollsBackBothWritesWhenHistoryInsertFails() throws SQLException {
        when(employeeDao.findDepartmentIdForUpdate(any(), eq(5L))).thenReturn(Optional.of(1));
        when(historyDao.insert(any(), any())).thenThrow(new SQLException("disk full", "53100"));

        assertThrows(RuntimeException.class, () -> service.transferEmployee(5, 2, "moving"));

        verify(employeeDao).updateDepartment(eq(connection), eq(5L), eq(2)); // step 1 ran ...
        verify(connection).rollback();                                       // ... and was rolled back
        verify(connection, never()).commit();
    }

    @Test
    void transferRejectsUnknownEmployeeAndSameDepartment() throws SQLException {
        when(employeeDao.findDepartmentIdForUpdate(any(), eq(404L))).thenReturn(Optional.empty());
        when(employeeDao.findDepartmentIdForUpdate(any(), eq(5L))).thenReturn(Optional.of(3));

        assertThrows(EmployeeNotFoundException.class, () -> service.transferEmployee(404, 2, null));
        assertThrows(InvalidEmployeeDataException.class, () -> service.transferEmployee(5, 3, null));
        verify(employeeDao, never()).updateDepartment(any(), anyLong(), anyInt());
        verify(connection, never()).commit();
    }

    @Test
    void pagingParametersAreChecked() {
        assertThrows(InvalidEmployeeDataException.class,
                () -> service.findAll(com.example.employeemanager.model.EmployeeSortColumn.ID, com.example.employeemanager.model.SortDirection.ASC, 0, 0));
        assertThrows(InvalidEmployeeDataException.class,
                () -> service.findAll(com.example.employeemanager.model.EmployeeSortColumn.ID, com.example.employeemanager.model.SortDirection.ASC, 10, -1));
    }
}
