package com.example.employeemanager.demo;

import com.example.employeemanager.dao.DepartmentDao;
import com.example.employeemanager.dao.EmployeeDao;
import com.example.employeemanager.exception.InvalidEmployeeDataException;
import com.example.employeemanager.jdbc.TransactionManager;
import com.example.employeemanager.model.Department;
import com.example.employeemanager.model.Employee;
import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.time.LocalDate;
import java.util.List;

/**
 * Helper that creates and removes the throw-away rows used by the demonstrations. Demo rows always use e-mail
 * addresses ending in {@code @demo.example.com}, so they are easy to recognise and are always cleaned up.
 */
class DemoData {

    static final String DEMO_DOMAIN = "@demo.example.com";

    private final TransactionManager transactions;
    private final EmployeeDao employeeDao;
    private final DepartmentDao departmentDao;

    DemoData(TransactionManager transactions, EmployeeDao employeeDao, DepartmentDao departmentDao) {
        this.transactions = transactions;
        this.employeeDao = employeeDao;
        this.departmentDao = departmentDao;
    }

    /** @return the ids of two different departments to move demo employees between */
    int[] twoDepartmentIds() {
        List<Department> all = transactions.read("demoDepartments", departmentDao::findAll);
        if (all.size() < 2) {
            throw new InvalidEmployeeDataException("The demonstrations need at least two departments");
        }
        return new int[] {all.get(0).departmentId(), all.get(1).departmentId()};
    }

    /** Inserts a demo employee and returns its id. */
    long createEmployee(String emailLocalPart, String firstName, int departmentId, BigDecimal salary) {
        Employee demo = Employee.create(firstName, "Demo", emailLocalPart + DEMO_DOMAIN, salary, departmentId, LocalDate.now());
        return transactions.inTransaction("createDemoEmployee",
                c -> employeeDao.insert(c, demo).employeeId());
    }

    /** Deletes demo rows whose e-mail starts with the given prefix (history rows are removed by ON DELETE CASCADE). */
    void deleteByPrefix(String emailPrefix) {
        transactions.inTransaction("cleanupDemoData", c -> {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM employee WHERE email LIKE ?")) {
                ps.setString(1, emailPrefix + "%" + DEMO_DOMAIN);
                return ps.executeUpdate();
            }
        });
    }
}
