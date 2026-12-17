package com.example.employeemanager.presentation;

import com.example.employeemanager.config.AppConfig;
import com.example.employeemanager.demo.DemoSuite;
import com.example.employeemanager.exception.EmployeeManagerException;
import com.example.employeemanager.exception.InvalidEmployeeDataException;
import com.example.employeemanager.metadata.DatabaseMetadataService;
import com.example.employeemanager.model.BatchResult;
import com.example.employeemanager.model.CommitMode;
import com.example.employeemanager.model.Department;
import com.example.employeemanager.model.Employee;
import com.example.employeemanager.model.EmployeeHistory;
import com.example.employeemanager.model.EmployeeSortColumn;
import com.example.employeemanager.model.SortDirection;
import com.example.employeemanager.service.DepartmentService;
import com.example.employeemanager.service.EmployeeService;
import com.example.employeemanager.util.SampleDataGenerator;
import com.example.employeemanager.util.TablePrinter;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Presentation layer: the interactive, menu-driven console interface.
 *
 * <p>This class only reads input, calls services and prints results. It contains no SQL and no business rules.
 * Application exceptions are caught here and shown as readable messages so that one failed action never ends the program.
 */
public class ConsoleMenu {

    private static final Logger log = LoggerFactory.getLogger(ConsoleMenu.class);
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int SAMPLE_SIZE = 10_000;

    private final ConsoleInput in;
    private final PrintStream out;
    private final AppConfig config;
    private final EmployeeService employeeService;
    private final DepartmentService departmentService;
    private final DatabaseMetadataService metadataService;
    private final DemoSuite demos;

    public ConsoleMenu(ConsoleInput in, PrintStream out, AppConfig config, EmployeeService employeeService,
                       DepartmentService departmentService, DatabaseMetadataService metadataService, DemoSuite demos) {
        this.in = in;
        this.out = out;
        this.config = config;
        this.employeeService = employeeService;
        this.departmentService = departmentService;
        this.metadataService = metadataService;
        this.demos = demos;
    }

    /** Runs the main loop until the user chooses Exit or input ends. */
    public void run() {
        out.println();
        out.println("=============================================");
        out.println("        EMPLOYEE DATABASE MANAGER");
        out.println("=============================================");
        boolean running = true;
        while (running) {
            printMainMenu();
            try {
                String choice = in.readLine("Choose an option: ");
                running = dispatch(choice);
            } catch (ConsoleInput.EndOfInputException e) {
                out.println();
                running = false;
            } catch (EmployeeManagerException e) {
                log.warn("Operation failed: {}", e.getMessage());
                out.println("ERROR: " + e.getMessage());
            } catch (SQLException e) {
                log.error("Unexpected SQL error", e);
                out.println("ERROR: database error (SQLState " + e.getSQLState() + ")");
            } catch (RuntimeException e) {
                log.error("Unexpected error", e);
                out.println("UNEXPECTED ERROR: " + e.getMessage() + " (details are in logs/employee-manager.log)");
            }
        }
        out.println("Goodbye.");
    }

    private void printMainMenu() {
        out.println();
        out.println("--- MAIN MENU ---");
        out.println(" 1. Add an employee");
        out.println(" 2. View all employees");
        out.println(" 3. Find an employee by ID");
        out.println(" 4. Update employee information");
        out.println(" 5. Delete an employee");
        out.println(" 6. Search employees by department");
        out.println(" 7. Transfer employees between departments / view history");
        out.println(" 8. Bulk insert employees (JDBC batch)");
        out.println(" 9. Bulk update salaries (JDBC batch)");
        out.println("10. Display database metadata");
        out.println("11. Transaction management demonstrations");
        out.println("12. Transaction isolation demonstrations");
        out.println("13. Connection pool information");
        out.println("14. SQL injection prevention demonstration");
        out.println("15. JDBC API demonstrations (DriverManager vs DataSource, execute methods)");
        out.println(" 0. Exit");
    }

    /** @return {@code false} when the application should stop */
    private boolean dispatch(String choice) throws SQLException {
        switch (choice) {
            case "1" -> addEmployee();
            case "2" -> viewAll();
            case "3" -> findById();
            case "4" -> updateEmployee();
            case "5" -> deleteEmployee();
            case "6" -> searchByDepartment();
            case "7" -> transferMenu();
            case "8" -> bulkInsert();
            case "9" -> bulkUpdateSalaries();
            case "10" -> metadataMenu();
            case "11" -> transactionMenu();
            case "12" -> isolationMenu();
            case "13" -> poolMenu();
            case "14" -> demos.sqlInjection().run();
            case "15" -> jdbcApiMenu();
            case "0" -> {
                return false;
            }
            default -> out.println("Unknown option '" + choice + "'. Please enter a number from the menu.");
        }
        return true;
    }

    // ------------------------------------------------------------------ CRUD

    private void addEmployee() {
        out.println("--- Add employee ---");
        String first = in.readLine("First name: ");
        String last = in.readLine("Last name: ");
        String email = in.readLine("Email: ");
        BigDecimal salary = in.readDecimal("Salary: ", null);
        printDepartments();
        int departmentId = in.readInt("Department id: ", null);
        LocalDate joining = in.readDate("Joining date (yyyy-MM-dd)", LocalDate.now());

        Employee saved = employeeService.addEmployee(
                Employee.create(first, last, email, salary, departmentId, joining));
        out.println("Employee created:");
        printEmployees(List.of(saved));
    }

    private void viewAll() {
        EmployeeSortColumn column = EmployeeSortColumn.fromInput(
                in.readString("Sort by (" + EmployeeSortColumn.allowedValues() + ")", "ID"));
        SortDirection direction = SortDirection.fromInput(in.readString("Direction (ASC/DESC)", "ASC"));
        int pageSize = in.readInt("Rows per page", 20);
        long total = employeeService.countAll();
        out.println("Total employees: " + total);
        paginate(total, pageSize, offset -> employeeService.findAll(column, direction, pageSize, offset));
    }

    private void findById() {
        long id = in.readLong("Employee id: ");
        printEmployees(List.of(employeeService.findById(id)));
    }

    private void updateEmployee() {
        long id = in.readLong("Employee id to update: ");
        Employee current = employeeService.findById(id);
        out.println("Current values (press Enter to keep them):");
        String first = in.readString("First name", current.firstName());
        String last = in.readString("Last name", current.lastName());
        String email = in.readString("Email", current.email());
        BigDecimal salary = in.readDecimal("Salary", current.salary());
        Employee changed = new Employee(id, first, last, email, salary, current.departmentId(), current.departmentName(),
                current.joiningDate(), current.createdAt(), current.updatedAt());
        Employee updated = employeeService.updateEmployee(changed);
        out.println("Employee updated:");
        printEmployees(List.of(updated));
        out.println("(To change the department use option 7 so the change is recorded in the history.)");
    }

    private void deleteEmployee() {
        long id = in.readLong("Employee id to delete: ");
        Employee employee = employeeService.findById(id);
        out.println("About to delete: " + employee.fullName() + " <" + employee.email() + ">");
        if (in.readYesNo("Are you sure?", false)) {
            employeeService.deleteEmployee(id);
            out.println("Employee " + id + " deleted.");
        } else {
            out.println("Cancelled.");
        }
    }

    private void searchByDepartment() {
        printDepartments();
        int departmentId = in.readInt("Department id: ", null);
        EmployeeSortColumn column = EmployeeSortColumn.fromInput(
                in.readString("Sort by (" + EmployeeSortColumn.allowedValues() + ")", "LAST_NAME"));
        SortDirection direction = SortDirection.fromInput(in.readString("Direction (ASC/DESC)", "ASC"));
        int pageSize = in.readInt("Rows per page", 20);
        long total = employeeService.countByDepartment(departmentId);
        out.println("Employees in department " + departmentId + ": " + total);
        paginate(total, pageSize, offset -> employeeService.findByDepartment(departmentId, column, direction, pageSize, offset));
    }

    // ------------------------------------------------------------------ transfers

    private void transferMenu() {
        out.println("--- Transfers ---");
        out.println("1. Transfer one employee (transaction: update + history)");
        out.println("2. Transfer ALL employees of a department to another (one transaction)");
        out.println("3. View the transfer history of an employee");
        out.println("4. View the most recent transfers");
        switch (in.readLine("Choose: ")) {
            case "1" -> {
                long id = in.readLong("Employee id: ");
                printDepartments();
                int target = in.readInt("New department id: ", null);
                String remarks = in.readString("Remarks", "Transfer via console");
                Employee moved = employeeService.transferEmployee(id, target, remarks);
                out.println("Transfer committed. " + moved.fullName() + " is now in " + moved.departmentName());
            }
            case "2" -> {
                printDepartments();
                int from = in.readInt("Move employees FROM department id: ", null);
                int to = in.readInt("Move employees TO department id: ", null);
                out.println("This will move " + employeeService.countByDepartment(from) + " employee(s).");
                if (in.readYesNo("Continue?", false)) {
                    int moved = employeeService.transferDepartmentEmployees(from, to, "Bulk department transfer via console");
                    out.println("Moved " + moved + " employee(s) in one transaction.");
                }
            }
            case "3" -> printHistory(employeeService.getHistory(in.readLong("Employee id: ")));
            case "4" -> printHistory(employeeService.getRecentHistory(20));
            default -> out.println("Unknown option.");
        }
    }

    // ------------------------------------------------------------------ batch

    private void bulkInsert() {
        out.println("--- Bulk insert (JDBC batch) ---");
        int count = in.readInt("Number of sample employees", SAMPLE_SIZE);
        int batchSize = in.readInt("Batch (chunk) size", config.batchSize());
        CommitMode mode = readCommitMode();
        boolean injectDuplicate = in.readYesNo("Inject one duplicate e-mail to demonstrate failure handling?", false);

        List<Integer> departmentIds = new ArrayList<>();
        for (Department d : departmentService.findAll()) {
            departmentIds.add(d.departmentId());
        }
        List<Employee> employees = SampleDataGenerator.generate(count, departmentIds, SampleDataGenerator.newRunTag());
        if (injectDuplicate && employees.size() > 1) {
            Employee victim = employees.get(employees.size() / 2);
            employees.set(employees.size() / 2, Employee.create(victim.firstName(), victim.lastName(),
                    employees.get(0).email(), victim.salary(), victim.departmentId(), victim.joiningDate()));
            out.println("Injected a duplicate e-mail at row " + (employees.size() / 2 + 1) + ".");
        }
        BatchResult result = employeeService.bulkInsert(employees, batchSize, mode);
        out.println(result.summary());
        out.println("Employees in database now: " + employeeService.countAll());
    }

    private void bulkUpdateSalaries() {
        out.println("--- Bulk salary update (JDBC batch) ---");
        BigDecimal percent = in.readDecimal("Percentage change (e.g. 5 for +5%, -3 for -3%)", new BigDecimal("5"));
        printDepartments();
        String dept = in.readLine("Department id (Enter = all employees): ");
        Integer departmentId = dept.isEmpty() ? null : parseDepartmentId(dept);
        int batchSize = in.readInt("Batch (chunk) size", config.batchSize());
        CommitMode mode = readCommitMode();
        BatchResult result = employeeService.bulkUpdateSalaries(departmentId, percent, batchSize, mode);
        out.println(result.summary());
    }

    private CommitMode readCommitMode() {
        out.println("Commit mode: 1 = PER_CHUNK (commit after every chunk), 2 = ALL_OR_NOTHING (one commit at the end)");
        return "2".equals(in.readString("Choose", "1")) ? CommitMode.ALL_OR_NOTHING : CommitMode.PER_CHUNK;
    }

    // ------------------------------------------------------------------ submenus

    private void metadataMenu() {
        out.println("--- Database metadata ---");
        out.println("1. Database and driver information (DatabaseMetaData)");
        out.println("2. List tables");
        out.println("3. Table details: columns, keys, indexes (DatabaseMetaData)");
        out.println("4. Describe a query result (ResultSetMetaData)");
        switch (in.readLine("Choose: ")) {
            case "1" -> metadataService.printDatabaseInfo();
            case "2" -> metadataService.printTables();
            case "3" -> {
                metadataService.printTables();
                metadataService.printTableDetails(in.readString("Table name", "employee"));
            }
            case "4" -> {
                metadataService.printTables();
                metadataService.printResultSetMetadata(in.readString("Table name", "employee"));
            }
            default -> out.println("Unknown option.");
        }
    }

    private void transactionMenu() {
        out.println("--- Transaction management demonstrations ---");
        out.println("1. setAutoCommit(false), commit() and rollback()");
        out.println("2. Successful department transfer (commit both writes)");
        out.println("3. Failed department transfer (rollback both writes)");
        out.println("4. Savepoints (partial rollback)");
        out.println("5. Run all");
        switch (in.readLine("Choose: ")) {
            case "1" -> demos.transactions().commitAndRollback();
            case "2" -> demos.transactions().successfulTransfer();
            case "3" -> demos.transactions().failedTransferRollsBack();
            case "4" -> demos.transactions().savepoints();
            case "5" -> {
                demos.transactions().commitAndRollback();
                separator();
                demos.transactions().successfulTransfer();
                separator();
                demos.transactions().failedTransferRollsBack();
                separator();
                demos.transactions().savepoints();
            }
            default -> out.println("Unknown option.");
        }
    }

    private void isolationMenu() {
        out.println("--- Transaction isolation demonstrations (two connections, A and B) ---");
        out.println("1. Isolation levels: setTransactionIsolation / getTransactionIsolation");
        out.println("2. READ COMMITTED: non-repeatable read");
        out.println("3. REPEATABLE READ: stable snapshot and serialization failure");
        out.println("4. Write skew: REPEATABLE READ vs SERIALIZABLE, with retry");
        out.println("5. Run all");
        switch (in.readLine("Choose: ")) {
            case "1" -> demos.isolation().showIsolationLevels();
            case "2" -> demos.isolation().readCommitted();
            case "3" -> demos.isolation().repeatableRead();
            case "4" -> demos.isolation().writeSkew();
            case "5" -> demos.isolation().runAll();
            default -> out.println("Unknown option.");
        }
    }

    private void poolMenu() {
        out.println("--- Connection pool ---");
        demos.pool().printPoolInfo();
        out.println();
        if (in.readYesNo("Run the borrow/return demonstration?", true)) {
            demos.pool().borrowAndReturn();
        }
    }

    private void jdbcApiMenu() throws SQLException {
        out.println("--- JDBC API demonstrations ---");
        out.println("1. DriverManager versus DataSource");
        out.println("2. executeQuery(), executeUpdate() and execute()");
        switch (in.readLine("Choose: ")) {
            case "1" -> demos.jdbcApi().driverManagerVersusDataSource();
            case "2" -> demos.jdbcApi().executeMethods();
            default -> out.println("Unknown option.");
        }
    }

    // ------------------------------------------------------------------ printing helpers

    @FunctionalInterface
    private interface PageLoader {
        List<Employee> load(int offset);
    }

    private void paginate(long total, int pageSize, PageLoader loader) {
        if (pageSize < 1) {
            throw new InvalidEmployeeDataException("Rows per page must be at least 1");
        }
        int offset = 0;
        while (offset < total || offset == 0) {
            List<Employee> page = loader.load(offset);
            printEmployees(page);
            offset += pageSize;
            if (offset >= total) {
                break;
            }
            out.println("Showing " + Math.min(offset, total) + " of " + total);
            if (!"n".equalsIgnoreCase(in.readLine("[N]ext page or Enter to stop: "))) {
                break;
            }
        }
    }

    private void printEmployees(List<Employee> employees) {
        if (employees.isEmpty()) {
            out.println("(no employees)");
            return;
        }
        List<List<String>> rows = new ArrayList<>();
        for (Employee e : employees) {
            rows.add(List.of(String.valueOf(e.employeeId()), e.fullName(), e.email(), e.salary().toPlainString(),
                    String.valueOf(e.departmentName()), String.valueOf(e.joiningDate())));
        }
        TablePrinter.print(out, List.of("ID", "NAME", "EMAIL", "SALARY", "DEPARTMENT", "JOINED"), rows);
    }

    private void printDepartments() {
        List<List<String>> rows = new ArrayList<>();
        for (Department d : departmentService.findAll()) {
            rows.add(List.of(String.valueOf(d.departmentId()), d.departmentName(), String.valueOf(d.location())));
        }
        TablePrinter.print(out, List.of("ID", "DEPARTMENT", "LOCATION"), rows);
    }

    private void printHistory(List<EmployeeHistory> history) {
        if (history.isEmpty()) {
            out.println("(no transfer history)");
            return;
        }
        List<List<String>> rows = new ArrayList<>();
        for (EmployeeHistory h : history) {
            rows.add(List.of(String.valueOf(h.historyId()), String.valueOf(h.employeeId()),
                    String.valueOf(h.oldDepartmentId()), String.valueOf(h.newDepartmentId()),
                    h.changedAt() == null ? "" : h.changedAt().format(TIMESTAMP), String.valueOf(h.remarks())));
        }
        TablePrinter.print(out, List.of("HISTORY_ID", "EMPLOYEE_ID", "FROM_DEPT", "TO_DEPT", "CHANGED_AT", "REMARKS"), rows);
    }

    private static Integer parseDepartmentId(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw new InvalidEmployeeDataException("'" + text + "' is not a valid department id");
        }
    }

    private void separator() {
        out.println();
        out.println("-------------------------------------------------");
    }
}
