package com.example.employeemanager.support;

import com.example.employeemanager.config.AppConfig;
import com.example.employeemanager.dao.DepartmentDao;
import com.example.employeemanager.dao.EmployeeDao;
import com.example.employeemanager.dao.EmployeeHistoryDao;
import com.example.employeemanager.dao.impl.JdbcDepartmentDao;
import com.example.employeemanager.dao.impl.JdbcEmployeeDao;
import com.example.employeemanager.dao.impl.JdbcEmployeeHistoryDao;
import com.example.employeemanager.demo.DemoSuite;
import com.example.employeemanager.exception.DatabaseExceptionTranslator;
import com.example.employeemanager.jdbc.TransactionManager;
import com.example.employeemanager.service.BatchProcessor;
import com.example.employeemanager.service.DepartmentService;
import com.example.employeemanager.service.impl.DepartmentServiceImpl;
import com.example.employeemanager.service.impl.EmployeeServiceImpl;
import com.example.employeemanager.util.EmployeeValidator;
import com.zaxxer.hikari.HikariDataSource;
import java.io.PrintStream;

/** Wires the real service stack on top of a test database; the history DAO can be replaced to inject failures. */
public final class TestServices {

    public final TransactionManager transactions;
    public final EmployeeDao employeeDao = new JdbcEmployeeDao();
    public final DepartmentDao departmentDao = new JdbcDepartmentDao();
    public final EmployeeHistoryDao historyDao;
    public final EmployeeServiceImpl employees;
    public final DepartmentService departments;
    private final HikariDataSource pool;

    private TestServices(HikariDataSource pool, EmployeeHistoryDao historyDao) {
        this.pool = pool;
        this.historyDao = historyDao;
        this.transactions = new TransactionManager(pool, new DatabaseExceptionTranslator());
        this.employees = new EmployeeServiceImpl(transactions, employeeDao, departmentDao, historyDao,
                new EmployeeValidator(), new BatchProcessor(transactions));
        this.departments = new DepartmentServiceImpl(transactions, departmentDao);
    }

    public static TestServices create(HikariDataSource pool) {
        return new TestServices(pool, new JdbcEmployeeHistoryDao());
    }

    public static TestServices createWithHistoryDao(HikariDataSource pool, EmployeeHistoryDao historyDao) {
        return new TestServices(pool, historyDao);
    }

    public int firstDepartmentId() {
        return departments.findAll().get(0).departmentId();
    }

    public int secondDepartmentId() {
        return departments.findAll().get(1).departmentId();
    }

    public DemoSuite demos(AppConfig config, PrintStream out) {
        return new DemoSuite(pool, config, transactions, employees, employeeDao, departmentDao, historyDao, out);
    }
}
