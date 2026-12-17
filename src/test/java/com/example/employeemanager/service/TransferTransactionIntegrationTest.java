package com.example.employeemanager.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.employeemanager.dao.impl.JdbcEmployeeHistoryDao;
import com.example.employeemanager.exception.DatabaseOperationException;
import com.example.employeemanager.exception.EmployeeNotFoundException;
import com.example.employeemanager.exception.InvalidEmployeeDataException;
import com.example.employeemanager.model.Employee;
import com.example.employeemanager.model.EmployeeHistory;
import com.example.employeemanager.support.IntegrationTestBase;
import com.example.employeemanager.support.TestServices;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Proves the department transfer is atomic: employee update and history insert commit or roll back together. */
class TransferTransactionIntegrationTest extends IntegrationTestBase {

    /** History DAO that always fails, simulating a problem in the SECOND step of the transaction. */
    private static class FailingHistoryDao extends JdbcEmployeeHistoryDao {
        @Override
        public EmployeeHistory insert(Connection connection, EmployeeHistory history) throws SQLException {
            throw new SQLException("simulated failure while writing history", "XX000");
        }
    }

    private Employee add(TestServices s, String email, int departmentId) {
        return s.employees.addEmployee(Employee.create("Tina", "Transfer", email, new BigDecimal("1000.00"),
                departmentId, LocalDate.now()));
    }

    @Test
    void successfulTransferUpdatesEmployeeAndWritesHistory() {
        TestServices s = TestServices.create(dataSource());
        Employee e = add(s, "t1@example.com", s.firstDepartmentId());

        Employee moved = s.employees.transferEmployee(e.employeeId(), s.secondDepartmentId(), "promotion");

        assertEquals(s.secondDepartmentId(), moved.departmentId());
        List<EmployeeHistory> history = s.employees.getHistory(e.employeeId());
        assertEquals(1, history.size());
        assertEquals(s.firstDepartmentId(), history.get(0).oldDepartmentId());
        assertEquals(s.secondDepartmentId(), history.get(0).newDepartmentId());
        assertEquals("promotion", history.get(0).remarks());
    }

    @Test
    void failureInHistoryInsertRollsBackTheDepartmentUpdate() {
        TestServices good = TestServices.create(dataSource());
        TestServices failing = TestServices.createWithHistoryDao(dataSource(), new FailingHistoryDao());
        Employee e = add(good, "t2@example.com", good.firstDepartmentId());

        assertThrows(DatabaseOperationException.class,
                () -> failing.employees.transferEmployee(e.employeeId(), good.secondDepartmentId(), "will fail"));

        assertEquals(good.firstDepartmentId(), good.employees.findById(e.employeeId()).departmentId(),
                "step 1 (UPDATE) must have been rolled back");
        assertTrue(good.employees.getHistory(e.employeeId()).isEmpty());
    }

    @Test
    void transferToUnknownDepartmentRollsBackAndWritesNoHistory() {
        TestServices s = TestServices.create(dataSource());
        Employee e = add(s, "t3@example.com", s.firstDepartmentId());

        assertThrows(InvalidEmployeeDataException.class, () -> s.employees.transferEmployee(e.employeeId(), 999_999, null));

        assertEquals(s.firstDepartmentId(), s.employees.findById(e.employeeId()).departmentId());
        assertTrue(s.employees.getHistory(e.employeeId()).isEmpty());
    }

    @Test
    void transferRejectsUnknownEmployeeAndSameDepartment() {
        TestServices s = TestServices.create(dataSource());
        Employee e = add(s, "t4@example.com", s.firstDepartmentId());
        assertThrows(EmployeeNotFoundException.class, () -> s.employees.transferEmployee(999_999, s.secondDepartmentId(), null));
        assertThrows(InvalidEmployeeDataException.class,
                () -> s.employees.transferEmployee(e.employeeId(), s.firstDepartmentId(), null));
    }

    @Test
    void transferAllMovesEveryEmployeeWithHistory() {
        TestServices s = TestServices.create(dataSource());
        add(s, "m1@example.com", s.firstDepartmentId());
        add(s, "m2@example.com", s.firstDepartmentId());
        add(s, "m3@example.com", s.firstDepartmentId());

        int moved = s.employees.transferDepartmentEmployees(s.firstDepartmentId(), s.secondDepartmentId(), "merge");

        assertEquals(3, moved);
        assertEquals(0, s.employees.countByDepartment(s.firstDepartmentId()));
        assertEquals(3, s.employees.countByDepartment(s.secondDepartmentId()));
        assertEquals(3, s.employees.getRecentHistory(10).size());
    }

    @Test
    void transferAllIsAtomicWhenHistoryFails() {
        TestServices good = TestServices.create(dataSource());
        TestServices failing = TestServices.createWithHistoryDao(dataSource(), new FailingHistoryDao());
        add(good, "n1@example.com", good.firstDepartmentId());
        add(good, "n2@example.com", good.firstDepartmentId());

        assertThrows(DatabaseOperationException.class,
                () -> failing.employees.transferDepartmentEmployees(good.firstDepartmentId(), good.secondDepartmentId(), "x"));

        assertEquals(2, good.employees.countByDepartment(good.firstDepartmentId()), "nobody was moved");
        assertEquals(0, good.employees.countByDepartment(good.secondDepartmentId()));
    }
}
