package com.example.employeemanager.util;

import com.example.employeemanager.exception.InvalidEmployeeDataException;
import com.example.employeemanager.model.Employee;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Business-level input validation, performed <em>before</em> any database work.
 *
 * <p>Validation is a first line of defence and gives friendly messages; it is not what prevents SQL injection
 * (that is the job of {@code PreparedStatement}). The database constraints remain the final authority.
 */
public class EmployeeValidator {

    public static final int MAX_NAME_LENGTH = 100;
    public static final int MAX_EMAIL_LENGTH = 255;
    public static final int MAX_REMARKS_LENGTH = 500;
    /** NUMERIC(12,2) allows 10 digits before the decimal point. */
    public static final BigDecimal MAX_SALARY = new BigDecimal("9999999999.99");

    private static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    /**
     * Validates an employee and collects <b>all</b> problems, so the user can fix them in one go.
     *
     * @throws InvalidEmployeeDataException listing every violated rule
     */
    public void validate(Employee employee) {
        List<String> errors = new ArrayList<>();
        if (employee == null) {
            throw new InvalidEmployeeDataException("Employee must not be null");
        }
        checkName("First name", employee.firstName(), errors);
        checkName("Last name", employee.lastName(), errors);
        checkEmail(employee.email(), errors);
        checkSalary(employee.salary(), errors);
        if (employee.departmentId() == null || employee.departmentId() <= 0) {
            errors.add("Department id must be a positive number");
        }
        if (employee.joiningDate() == null) {
            errors.add("Joining date is required");
        } else if (employee.joiningDate().isAfter(LocalDate.now())) {
            errors.add("Joining date cannot be in the future");
        }
        if (!errors.isEmpty()) {
            throw InvalidEmployeeDataException.ofErrors(errors);
        }
    }

    /** Validates the optional remarks text of a transfer. */
    public void validateRemarks(String remarks) {
        if (remarks != null && remarks.length() > MAX_REMARKS_LENGTH) {
            throw new InvalidEmployeeDataException("Remarks must not exceed " + MAX_REMARKS_LENGTH + " characters");
        }
    }

    /** Validates a batch size chosen by the user. */
    public void validateBatchSize(int batchSize) {
        if (batchSize < 1 || batchSize > 50_000) {
            throw new InvalidEmployeeDataException("Batch size must be between 1 and 50000");
        }
    }

    private static void checkName(String label, String value, List<String> errors) {
        if (value == null || value.isBlank()) {
            errors.add(label + " is required");
        } else if (value.trim().length() > MAX_NAME_LENGTH) {
            errors.add(label + " must not exceed " + MAX_NAME_LENGTH + " characters");
        }
    }

    private static void checkEmail(String email, List<String> errors) {
        if (email == null || email.isBlank()) {
            errors.add("Email is required");
        } else if (email.trim().length() > MAX_EMAIL_LENGTH) {
            errors.add("Email must not exceed " + MAX_EMAIL_LENGTH + " characters");
        } else if (!EMAIL.matcher(email.trim()).matches()) {
            errors.add("Email format is invalid");
        }
    }

    private static void checkSalary(BigDecimal salary, List<String> errors) {
        if (salary == null) {
            errors.add("Salary is required");
        } else if (salary.signum() < 0) {
            errors.add("Salary must not be negative");
        } else if (salary.compareTo(MAX_SALARY) > 0) {
            errors.add("Salary must not exceed " + MAX_SALARY.toPlainString());
        }
    }
}
