package com.example.employeemanager.demo;

import com.example.employeemanager.config.AppConfig;
import com.example.employeemanager.dao.DepartmentDao;
import com.example.employeemanager.dao.EmployeeDao;
import com.example.employeemanager.dao.EmployeeHistoryDao;
import com.example.employeemanager.jdbc.TransactionManager;
import com.example.employeemanager.service.EmployeeService;
import com.zaxxer.hikari.HikariDataSource;
import java.io.PrintStream;

/** Builds and exposes all demonstration classes with their shared dependencies. */
public class DemoSuite {

    private final ConnectionPoolDemo poolDemo;
    private final SqlInjectionDemo sqlInjectionDemo;
    private final JdbcApiDemo jdbcApiDemo;
    private final TransactionManagementDemo transactionDemo;
    private final TransactionIsolationDemo isolationDemo;

    public DemoSuite(HikariDataSource pool, AppConfig config, TransactionManager transactions,
                     EmployeeService employeeService, EmployeeDao employeeDao, DepartmentDao departmentDao,
                     EmployeeHistoryDao historyDao, PrintStream out) {
        DemoData data = new DemoData(transactions, employeeDao, departmentDao);
        this.poolDemo = new ConnectionPoolDemo(pool, out);
        this.sqlInjectionDemo = new SqlInjectionDemo(pool, out);
        this.jdbcApiDemo = new JdbcApiDemo(pool, config, out);
        this.transactionDemo = new TransactionManagementDemo(transactions, pool, employeeService, employeeDao,
                historyDao, data, out);
        this.isolationDemo = new TransactionIsolationDemo(transactions, pool, data, out);
    }

    public ConnectionPoolDemo pool() {
        return poolDemo;
    }

    public SqlInjectionDemo sqlInjection() {
        return sqlInjectionDemo;
    }

    public JdbcApiDemo jdbcApi() {
        return jdbcApiDemo;
    }

    public TransactionManagementDemo transactions() {
        return transactionDemo;
    }

    public TransactionIsolationDemo isolation() {
        return isolationDemo;
    }
}
