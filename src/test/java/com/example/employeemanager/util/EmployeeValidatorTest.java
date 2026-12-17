package com.example.employeemanager.util;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.employeemanager.exception.InvalidEmployeeDataException;
import com.example.employeemanager.model.Employee;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class EmployeeValidatorTest {

    private final EmployeeValidator validator = new EmployeeValidator();

    private static Employee valid() {
        return Employee.create("Asha", "Rao", "asha.rao@example.com", new BigDecimal("50000.00"), 1, LocalDate.now());
    }

    @Test
    void acceptsValidEmployee() {
        assertDoesNotThrow(() -> validator.validate(valid()));
    }

    @Test
    void rejectsBlankNames() {
        Employee e = Employee.create(" ", "", "a@b.com", BigDecimal.TEN, 1, LocalDate.now());
        InvalidEmployeeDataException ex = assertThrows(InvalidEmployeeDataException.class, () -> validator.validate(e));
        assertTrue(ex.getMessage().contains("First name is required"));
        assertTrue(ex.getMessage().contains("Last name is required"), "all problems are reported together");
    }

    @Test
    void rejectsBadEmail() {
        Employee e = Employee.create("A", "B", "not-an-email", BigDecimal.TEN, 1, LocalDate.now());
        assertThrows(InvalidEmployeeDataException.class, () -> validator.validate(e));
    }

    @Test
    void rejectsNegativeSalary() {
        Employee e = Employee.create("A", "B", "a@b.com", new BigDecimal("-0.01"), 1, LocalDate.now());
        InvalidEmployeeDataException ex = assertThrows(InvalidEmployeeDataException.class, () -> validator.validate(e));
        assertTrue(ex.getMessage().contains("negative"));
    }

    @Test
    void rejectsSalaryTooLargeForColumn() {
        Employee e = Employee.create("A", "B", "a@b.com", new BigDecimal("10000000000.00"), 1, LocalDate.now());
        assertThrows(InvalidEmployeeDataException.class, () -> validator.validate(e));
    }

    @Test
    void rejectsFutureJoiningDateAndMissingDepartment() {
        Employee e = Employee.create("A", "B", "a@b.com", BigDecimal.TEN, null, LocalDate.now().plusDays(1));
        InvalidEmployeeDataException ex = assertThrows(InvalidEmployeeDataException.class, () -> validator.validate(e));
        assertTrue(ex.getMessage().contains("future"));
        assertTrue(ex.getMessage().contains("Department"));
    }

    @Test
    void rejectsTooLongRemarksAndBadBatchSize() {
        assertThrows(InvalidEmployeeDataException.class, () -> validator.validateRemarks("x".repeat(501)));
        assertThrows(InvalidEmployeeDataException.class, () -> validator.validateBatchSize(0));
        assertDoesNotThrow(() -> validator.validateBatchSize(500));
    }
}
