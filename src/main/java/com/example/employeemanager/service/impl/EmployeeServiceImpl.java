package com.example.employeemanager.service.impl;

import com.example.employeemanager.dao.DepartmentDao;
import com.example.employeemanager.dao.EmployeeDao;
import com.example.employeemanager.dao.EmployeeHistoryDao;
import com.example.employeemanager.exception.EmployeeNotFoundException;
import com.example.employeemanager.exception.InvalidEmployeeDataException;
import com.example.employeemanager.jdbc.TransactionManager;
import com.example.employeemanager.model.BatchResult;
import com.example.employeemanager.model.CommitMode;
import com.example.employeemanager.model.Employee;
import com.example.employeemanager.model.EmployeeHistory;
import com.example.employeemanager.model.EmployeeSortColumn;
import com.example.employeemanager.model.SortDirection;
import com.example.employeemanager.service.BatchProcessor;
import com.example.employeemanager.service.EmployeeService;
import com.example.employeemanager.util.EmployeeValidator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Default {@link EmployeeService}.
 *
 * <p>Transaction boundaries are visible in this class: every write is wrapped in
 * {@link TransactionManager#inTransaction}, and the lambda passed there receives the single {@code Connection} that
 * every DAO call inside it must use.
 */
public class EmployeeServiceImpl implements EmployeeService {

    private static final Logger log = LoggerFactory.getLogger(EmployeeServiceImpl.class);
    private static final int MAX_PAGE_SIZE = 1_000;

    private final TransactionManager transactions;
    private final EmployeeDao employeeDao;
    private final DepartmentDao departmentDao;
    private final EmployeeHistoryDao historyDao;
    private final EmployeeValidator validator;
    private final BatchProcessor batchProcessor;

    public EmployeeServiceImpl(TransactionManager transactions, EmployeeDao employeeDao, DepartmentDao departmentDao,
                               EmployeeHistoryDao historyDao, EmployeeValidator validator, BatchProcessor batchProcessor) {
        this.transactions = transactions;
        this.employeeDao = employeeDao;
        this.departmentDao = departmentDao;
        this.historyDao = historyDao;
        this.validator = validator;
        this.batchProcessor = batchProcessor;
    }

    @Override
    public Employee addEmployee(Employee employee) {
        validator.validate(employee);
        Employee clean = employee.normalized();
        Employee saved = transactions.inTransaction("addEmployee", c -> {
            Employee inserted = employeeDao.insert(c, clean);
            return employeeDao.findById(c, inserted.employeeId()).orElse(inserted);
        });
        log.info("Employee created: id={}", saved.employeeId());
        return saved;
    }

    @Override
    public Employee findById(long employeeId) {
        return transactions.read("findEmployeeById", c -> employeeDao.findById(c, employeeId))
                .orElseThrow(() -> new EmployeeNotFoundException(employeeId));
    }

    @Override
    public List<Employee> findAll(EmployeeSortColumn sortColumn, SortDirection direction, int limit, int offset) {
        checkPaging(limit, offset);
        return transactions.read("listEmployees", c -> employeeDao.findAll(c, sortColumn, direction, limit, offset));
    }

    @Override
    public long countAll() {
        return transactions.read("countEmployees", employeeDao::count);
    }

    @Override
    public Employee updateEmployee(Employee employee) {
        if (employee == null || employee.employeeId() == null) {
            throw new InvalidEmployeeDataException("Employee id is required for an update");
        }
        validator.validate(employee);
        Employee clean = employee.normalized();
        Employee updated = transactions.inTransaction("updateEmployee", c -> {
            if (employeeDao.update(c, clean) == 0) {
                throw new EmployeeNotFoundException(clean.employeeId());
            }
            return employeeDao.findById(c, clean.employeeId()).orElseThrow(() -> new EmployeeNotFoundException(clean.employeeId()));
        });
        log.info("Employee updated: id={}", updated.employeeId());
        return updated;
    }

    @Override
    public void deleteEmployee(long employeeId) {
        transactions.inTransaction("deleteEmployee", c -> {
            if (employeeDao.deleteById(c, employeeId) == 0) {
                throw new EmployeeNotFoundException(employeeId);
            }
            return null;
        });
        log.info("Employee deleted: id={}", employeeId);
    }

    @Override
    public List<Employee> findByDepartment(int departmentId, EmployeeSortColumn sortColumn, SortDirection direction,
                                           int limit, int offset) {
        checkPaging(limit, offset);
        return transactions.read("findByDepartment", c -> {
            requireDepartment(c, departmentId);
            return employeeDao.findByDepartment(c, departmentId, sortColumn, direction, limit, offset);
        });
    }

    @Override
    public long countByDepartment(int departmentId) {
        return transactions.read("countByDepartment", c -> employeeDao.countByDepartment(c, departmentId));
    }

    @Override
    public Employee transferEmployee(long employeeId, int newDepartmentId, String remarks) {
        validator.validateRemarks(remarks);
        Employee moved = transactions.inTransaction("transferEmployee", c -> {
            // 1. Lock the employee row and learn the current department.
            int oldDepartmentId = employeeDao.findDepartmentIdForUpdate(c, employeeId)
                    .orElseThrow(() -> new EmployeeNotFoundException(employeeId));
            if (oldDepartmentId == newDepartmentId) {
                throw new InvalidEmployeeDataException("Employee is already in department " + newDepartmentId);
            }
            // 2. Change the department (a non-existent department fails here with a foreign key violation).
            employeeDao.updateDepartment(c, employeeId, newDepartmentId);
            // 3. Record the change. SAME connection => same transaction as step 2.
            historyDao.insert(c, EmployeeHistory.create(employeeId, oldDepartmentId, newDepartmentId, remarks));
            // If step 2 or 3 throws, TransactionManager rolls back BOTH; if we get here it commits BOTH.
            return employeeDao.findById(c, employeeId).orElseThrow(() -> new EmployeeNotFoundException(employeeId));
        });
        log.info("Employee {} transferred to department {}", employeeId, newDepartmentId);
        return moved;
    }

    @Override
    public int transferDepartmentEmployees(int fromDepartmentId, int toDepartmentId, String remarks) {
        validator.validateRemarks(remarks);
        if (fromDepartmentId == toDepartmentId) {
            throw new InvalidEmployeeDataException("Source and target department must be different");
        }
        int moved = transactions.inTransaction("transferDepartmentEmployees", c -> {
            requireDepartment(c, fromDepartmentId);
            requireDepartment(c, toDepartmentId);
            List<Long> ids = employeeDao.findIdsByDepartmentForUpdate(c, fromDepartmentId);
            for (long id : ids) {
                employeeDao.updateDepartment(c, id, toDepartmentId);
                historyDao.insert(c, EmployeeHistory.create(id, fromDepartmentId, toDepartmentId, remarks));
            }
            return ids.size();
        });
        log.info("Moved {} employees from department {} to {}", moved, fromDepartmentId, toDepartmentId);
        return moved;
    }

    @Override
    public List<EmployeeHistory> getHistory(long employeeId) {
        return transactions.read("employeeHistory", c -> {
            if (employeeDao.findById(c, employeeId).isEmpty()) {
                throw new EmployeeNotFoundException(employeeId);
            }
            return historyDao.findByEmployeeId(c, employeeId);
        });
    }

    @Override
    public List<EmployeeHistory> getRecentHistory(int limit) {
        return transactions.read("recentHistory", c -> historyDao.findRecent(c, limit));
    }

    @Override
    public BatchResult bulkInsert(List<Employee> employees, int batchSize, CommitMode commitMode) {
        validator.validateBatchSize(batchSize);
        List<Employee> clean = validateAll(employees);
        return batchProcessor.process("Bulk insert of employees", clean, batchSize, commitMode, employeeDao::batchInsert);
    }

    @Override
    public BatchResult bulkUpdateSalaries(Integer departmentId, BigDecimal percentChange, int batchSize,
                                          CommitMode commitMode) {
        validator.validateBatchSize(batchSize);
        if (percentChange == null || percentChange.compareTo(new BigDecimal("-100")) <= 0
                || percentChange.compareTo(new BigDecimal("1000")) > 0) {
            throw new InvalidEmployeeDataException("Percentage must be greater than -100 and at most 1000");
        }
        BigDecimal multiplier = BigDecimal.ONE.add(percentChange.divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP));
        List<Long> ids = transactions.read("selectEmployeesForRaise", c -> {
            if (departmentId != null) {
                requireDepartment(c, departmentId);
            }
            return employeeDao.findIds(c, departmentId);
        });
        return batchProcessor.process("Bulk salary update (" + percentChange.toPlainString() + "%)", ids, batchSize,
                commitMode, (c, chunk) -> employeeDao.batchMultiplySalary(c, chunk, multiplier));
    }

    // ------------------------------------------------------------------ helpers

    private List<Employee> validateAll(List<Employee> employees) {
        if (employees == null || employees.isEmpty()) {
            throw new InvalidEmployeeDataException("There are no employees to insert");
        }
        List<Employee> clean = new ArrayList<>(employees.size());
        List<String> problems = new ArrayList<>();
        int row = 0;
        for (Employee employee : employees) {
            row++;
            try {
                validator.validate(employee);
                clean.add(employee.normalized());
            } catch (InvalidEmployeeDataException e) {
                if (problems.size() < 5) { // do not flood the message when thousands of rows are bad
                    problems.add("row " + row + ": " + e.getMessage());
                }
            }
        }
        if (!problems.isEmpty()) {
            throw InvalidEmployeeDataException.ofErrors(problems);
        }
        return clean;
    }

    private void requireDepartment(java.sql.Connection connection, int departmentId) throws java.sql.SQLException {
        if (departmentDao.findById(connection, departmentId).isEmpty()) {
            throw new InvalidEmployeeDataException("Department not found with id: " + departmentId);
        }
    }

    private static void checkPaging(int limit, int offset) {
        if (limit < 1 || limit > MAX_PAGE_SIZE || offset < 0) {
            throw new InvalidEmployeeDataException("Page size must be 1-" + MAX_PAGE_SIZE + " and offset must not be negative");
        }
    }
}
