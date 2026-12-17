package com.example.employeemanager;

import com.example.employeemanager.config.AppConfig;
import com.example.employeemanager.config.DataSourceFactory;
import com.example.employeemanager.config.DatabaseInitializer;
import com.example.employeemanager.dao.DepartmentDao;
import com.example.employeemanager.dao.EmployeeDao;
import com.example.employeemanager.dao.EmployeeHistoryDao;
import com.example.employeemanager.dao.impl.JdbcDepartmentDao;
import com.example.employeemanager.dao.impl.JdbcEmployeeDao;
import com.example.employeemanager.dao.impl.JdbcEmployeeHistoryDao;
import com.example.employeemanager.demo.DemoSuite;
import com.example.employeemanager.exception.DatabaseExceptionTranslator;
import com.example.employeemanager.jdbc.TransactionManager;
import com.example.employeemanager.metadata.DatabaseMetadataService;
import com.example.employeemanager.presentation.ConsoleInput;
import com.example.employeemanager.presentation.ConsoleMenu;
import com.example.employeemanager.service.BatchProcessor;
import com.example.employeemanager.service.DepartmentService;
import com.example.employeemanager.service.EmployeeService;
import com.example.employeemanager.service.impl.DepartmentServiceImpl;
import com.example.employeemanager.service.impl.EmployeeServiceImpl;
import com.example.employeemanager.util.EmployeeValidator;
import com.zaxxer.hikari.HikariDataSource;
import java.io.InputStream;
import java.io.PrintStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Composition root: creates every component once and wires them together by constructor injection
 * (no framework). Owns the connection pool and closes it in {@link #close()}.
 */
public class ApplicationContext implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(ApplicationContext.class);

    private final HikariDataSource dataSource;
    private final ConsoleMenu menu;

    /**
     * Starts the pool, runs the Flyway migrations and wires the layers.
     *
     * @param config configuration
     * @param in     console input stream
     * @param out    console output stream
     */
    public ApplicationContext(AppConfig config, InputStream in, PrintStream out) {
        this.dataSource = DataSourceFactory.create(config);
        try {
            DatabaseInitializer.migrate(dataSource);

            DatabaseExceptionTranslator translator = new DatabaseExceptionTranslator();
            TransactionManager transactions = new TransactionManager(dataSource, translator);

            EmployeeDao employeeDao = new JdbcEmployeeDao();
            DepartmentDao departmentDao = new JdbcDepartmentDao();
            EmployeeHistoryDao historyDao = new JdbcEmployeeHistoryDao();

            EmployeeService employeeService = new EmployeeServiceImpl(transactions, employeeDao, departmentDao,
                    historyDao, new EmployeeValidator(), new BatchProcessor(transactions));
            DepartmentService departmentService = new DepartmentServiceImpl(transactions, departmentDao);
            DatabaseMetadataService metadata = new DatabaseMetadataService(transactions, out);
            DemoSuite demos = new DemoSuite(dataSource, config, transactions, employeeService, employeeDao,
                    departmentDao, historyDao, out);

            this.menu = new ConsoleMenu(new ConsoleInput(in, out), out, config, employeeService, departmentService,
                    metadata, demos);
        } catch (RuntimeException e) {
            dataSource.close(); // do not leak the pool if start-up fails half-way
            throw e;
        }
    }

    /** Runs the interactive console until the user exits. */
    public void run() {
        menu.run();
    }

    /** Shuts the connection pool down, closing all physical connections. */
    @Override
    public void close() {
        if (!dataSource.isClosed()) {
            log.info("Shutting down HikariCP pool");
            dataSource.close();
        }
    }
}
