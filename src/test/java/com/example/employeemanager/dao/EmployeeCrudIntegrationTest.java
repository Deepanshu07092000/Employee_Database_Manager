package com.example.employeemanager.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.employeemanager.exception.DuplicateEmployeeException;
import com.example.employeemanager.exception.EmployeeNotFoundException;
import com.example.employeemanager.exception.InvalidEmployeeDataException;
import com.example.employeemanager.model.Employee;
import com.example.employeemanager.model.EmployeeSortColumn;
import com.example.employeemanager.model.SortDirection;
import com.example.employeemanager.support.IntegrationTestBase;
import com.example.employeemanager.support.TestServices;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** CRUD behaviour and constraint translation against a real PostgreSQL database. */
class EmployeeCrudIntegrationTest extends IntegrationTestBase {

    private TestServices s;

    @BeforeEach
    void wire() {
        s = TestServices.create(dataSource());
    }

    private Employee sample(String email, String salary, int departmentId) {
        return Employee.create("Asha", "Rao", email, new BigDecimal(salary), departmentId, LocalDate.of(2023, 1, 15));
    }

    @Test
    void addThenFindReturnsStoredEmployeeWithDepartmentName() {
        Employee saved = s.employees.addEmployee(sample("ASHA.Rao@Example.com", "50000.00", s.firstDepartmentId()));

        assertNotNull(saved.employeeId());
        assertNotNull(saved.createdAt());
        assertNotNull(saved.departmentName());
        Employee found = s.employees.findById(saved.employeeId());
        assertEquals("asha.rao@example.com", found.email(), "e-mail is stored in lower case");
        assertEquals(new BigDecimal("50000.00"), found.salary());
        assertEquals(LocalDate.of(2023, 1, 15), found.joiningDate());
    }

    @Test
    void findUnknownIdThrowsNotFound() {
        assertThrows(EmployeeNotFoundException.class, () -> s.employees.findById(123_456));
    }

    @Test
    void updateChangesFieldsAndUpdatedAt() {
        Employee saved = s.employees.addEmployee(sample("u@example.com", "1000.00", s.firstDepartmentId()));
        Employee changed = new Employee(saved.employeeId(), "Neha", "Iyer", "neha@example.com", new BigDecimal("1234.50"),
                saved.departmentId(), null, saved.joiningDate(), null, null);

        Employee updated = s.employees.updateEmployee(changed);

        assertEquals("Neha", updated.firstName());
        assertEquals("neha@example.com", updated.email());
        assertEquals(new BigDecimal("1234.50"), updated.salary());
        assertFalse(updated.updatedAt().isBefore(updated.createdAt()));
    }

    @Test
    void updateOrDeleteUnknownEmployeeThrowsNotFound() {
        Employee ghost = sample("ghost@example.com", "1.00", s.firstDepartmentId()).withEmployeeId(999_999L);
        assertThrows(EmployeeNotFoundException.class, () -> s.employees.updateEmployee(ghost));
        assertThrows(EmployeeNotFoundException.class, () -> s.employees.deleteEmployee(999_999L));
    }

    @Test
    void deleteRemovesTheEmployee() {
        Employee saved = s.employees.addEmployee(sample("d@example.com", "1.00", s.firstDepartmentId()));
        s.employees.deleteEmployee(saved.employeeId());
        assertThrows(EmployeeNotFoundException.class, () -> s.employees.findById(saved.employeeId()));
        assertEquals(0, s.employees.countAll());
    }

    @Test
    void duplicateEmailIsRejectedEvenWithDifferentCase() {
        s.employees.addEmployee(sample("dup@example.com", "1.00", s.firstDepartmentId()));
        DuplicateEmployeeException ex = assertThrows(DuplicateEmployeeException.class,
                () -> s.employees.addEmployee(sample("DUP@example.com", "2.00", s.firstDepartmentId())));
        assertInstanceOf(SQLException.class, ex.getCause());
        assertEquals("23505", ((SQLException) ex.getCause()).getSQLState());
        assertEquals(1, s.employees.countAll(), "the failed insert left nothing behind");
    }

    @Test
    void foreignKeyViolationIsTranslated() {
        InvalidEmployeeDataException ex = assertThrows(InvalidEmployeeDataException.class,
                () -> s.employees.addEmployee(sample("fk@example.com", "1.00", 999_999)));
        assertEquals("23503", ((SQLException) ex.getCause()).getSQLState());
    }

    @Test
    void checkConstraintViolationIsTranslated() {
        // The validator would catch a negative salary first, so go straight to the DAO to hit the database constraint.
        Employee negative = sample("neg@example.com", "-5.00", s.firstDepartmentId());
        InvalidEmployeeDataException ex = assertThrows(InvalidEmployeeDataException.class,
                () -> s.transactions.inTransaction("insert negative", c -> s.employeeDao.insert(c, negative)));
        assertEquals("23514", ((SQLException) ex.getCause()).getSQLState());
    }

    @Test
    void listingSupportsAllowListedSortingAndPaging() {
        int dept = s.firstDepartmentId();
        s.employees.addEmployee(sample("a@example.com", "300.00", dept));
        s.employees.addEmployee(sample("b@example.com", "100.00", dept));
        s.employees.addEmployee(sample("c@example.com", "200.00", dept));

        List<Employee> bySalaryDesc = s.employees.findAll(EmployeeSortColumn.SALARY, SortDirection.DESC, 10, 0);
        assertEquals(List.of("a@example.com", "c@example.com", "b@example.com"),
                bySalaryDesc.stream().map(Employee::email).toList());

        List<Employee> secondPage = s.employees.findAll(EmployeeSortColumn.SALARY, SortDirection.ASC, 2, 2);
        assertEquals(1, secondPage.size());
        assertEquals("a@example.com", secondPage.get(0).email());
    }

    @Test
    void searchByDepartmentReturnsOnlyThatDepartment() {
        int d1 = s.firstDepartmentId();
        int d2 = s.secondDepartmentId();
        s.employees.addEmployee(sample("x1@example.com", "1.00", d1));
        s.employees.addEmployee(sample("x2@example.com", "1.00", d2));
        s.employees.addEmployee(sample("x3@example.com", "1.00", d2));

        List<Employee> result = s.employees.findByDepartment(d2, EmployeeSortColumn.EMAIL, SortDirection.ASC, 10, 0);
        assertEquals(2, result.size());
        assertTrue(result.stream().allMatch(e -> e.departmentId() == d2));
        assertEquals(2, s.employees.countByDepartment(d2));
        assertThrows(InvalidEmployeeDataException.class,
                () -> s.employees.findByDepartment(999_999, EmployeeSortColumn.ID, SortDirection.ASC, 10, 0));
    }
}
