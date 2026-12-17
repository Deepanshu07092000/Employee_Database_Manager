package com.example.employeemanager.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.employeemanager.exception.DuplicateEmployeeException;
import com.example.employeemanager.exception.InvalidEmployeeDataException;
import com.example.employeemanager.model.BatchResult;
import com.example.employeemanager.model.CommitMode;
import com.example.employeemanager.model.Department;
import com.example.employeemanager.model.Employee;
import com.example.employeemanager.support.IntegrationTestBase;
import com.example.employeemanager.support.TestServices;
import com.example.employeemanager.util.SampleDataGenerator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** JDBC batch processing against PostgreSQL: volume, chunking, commit modes and failure handling. */
class BatchProcessingIntegrationTest extends IntegrationTestBase {

    private TestServices s;

    @BeforeEach
    void wire() {
        s = TestServices.create(dataSource());
    }

    private List<Employee> generate(int count) {
        List<Integer> ids = s.departments.findAll().stream().map(Department::departmentId).toList();
        return new ArrayList<>(SampleDataGenerator.generate(count, ids, "it"));
    }

    @Test
    void insertsTenThousandEmployeesInChunksOf500() {
        BatchResult result = s.employees.bulkInsert(generate(10_000), 500, CommitMode.PER_CHUNK);

        assertEquals(10_000, result.successfulItems());
        assertEquals(0, result.failedItems());
        assertEquals(20, result.chunksCommitted());
        assertEquals(10_000, result.rowsAffected());
        assertEquals(10_000, s.employees.countAll());
    }

    @Test
    void perChunkModeKeepsGoodChunksWhenOneChunkHasADuplicate() {
        List<Employee> employees = generate(25);
        Employee victim = employees.get(14); // lives in chunk 2 (rows 11-20)
        employees.set(14, Employee.create(victim.firstName(), victim.lastName(), employees.get(0).email(),
                victim.salary(), victim.departmentId(), victim.joiningDate()));

        BatchResult result = s.employees.bulkInsert(employees, 10, CommitMode.PER_CHUNK);

        assertEquals(15, result.successfulItems());
        assertEquals(10, result.failedItems());
        assertEquals(2, result.chunksCommitted());
        assertEquals(1, result.chunksFailed());
        assertEquals(1, result.errors().size());
        assertEquals(15, s.employees.countAll(), "chunks 1 and 3 are committed, chunk 2 is not");
    }

    @Test
    void allOrNothingModeLeavesNothingBehindOnFailure() {
        List<Employee> employees = generate(25);
        Employee victim = employees.get(24);
        employees.set(24, Employee.create(victim.firstName(), victim.lastName(), employees.get(0).email(),
                victim.salary(), victim.departmentId(), victim.joiningDate()));

        assertThrows(DuplicateEmployeeException.class, () -> s.employees.bulkInsert(employees, 10, CommitMode.ALL_OR_NOTHING));

        assertEquals(0, s.employees.countAll(), "the two good chunks were rolled back as well");
    }

    @Test
    void invalidRowsAreRejectedBeforeAnyDatabaseWork() {
        List<Employee> employees = generate(5);
        employees.set(3, Employee.create("", "X", "bad", new BigDecimal("-1"), 1, LocalDate.now()));
        InvalidEmployeeDataException ex = assertThrows(InvalidEmployeeDataException.class,
                () -> s.employees.bulkInsert(employees, 10, CommitMode.PER_CHUNK));
        assertTrue(ex.getMessage().contains("row 4"));
        assertEquals(0, s.employees.countAll());
    }

    @Test
    void bulkSalaryUpdateAppliesPercentageInChunks() {
        int dept = s.firstDepartmentId();
        String[] salaries = {"1000.00", "2000.00", "3333.33"};
        long[] ids = new long[3];
        for (int i = 0; i < 3; i++) {
            ids[i] = s.employees.addEmployee(Employee.create("S", "R", "s" + i + "@example.com",
                    new BigDecimal(salaries[i]), dept, LocalDate.now())).employeeId();
        }

        BatchResult result = s.employees.bulkUpdateSalaries(null, new BigDecimal("10"), 2, CommitMode.PER_CHUNK);

        assertEquals(3, result.successfulItems());
        assertEquals(2, result.chunksCommitted());
        assertEquals(new BigDecimal("1100.00"), s.employees.findById(ids[0]).salary());
        assertEquals(new BigDecimal("2200.00"), s.employees.findById(ids[1]).salary());
        assertEquals(new BigDecimal("3666.66"), s.employees.findById(ids[2]).salary());
    }

    @Test
    void bulkSalaryUpdateCanBeLimitedToOneDepartment() {
        int d1 = s.firstDepartmentId();
        int d2 = s.secondDepartmentId();
        long a = s.employees.addEmployee(Employee.create("A", "A", "a@example.com", new BigDecimal("100.00"), d1, LocalDate.now())).employeeId();
        long b = s.employees.addEmployee(Employee.create("B", "B", "b@example.com", new BigDecimal("100.00"), d2, LocalDate.now())).employeeId();

        s.employees.bulkUpdateSalaries(d1, new BigDecimal("-50"), 10, CommitMode.ALL_OR_NOTHING);

        assertEquals(new BigDecimal("50.00"), s.employees.findById(a).salary());
        assertEquals(new BigDecimal("100.00"), s.employees.findById(b).salary());
    }

    @Test
    void absurdPercentagesAreRejected() {
        assertThrows(InvalidEmployeeDataException.class,
                () -> s.employees.bulkUpdateSalaries(null, new BigDecimal("-100"), 10, CommitMode.PER_CHUNK));
        assertThrows(InvalidEmployeeDataException.class,
                () -> s.employees.bulkUpdateSalaries(null, new BigDecimal("5"), 0, CommitMode.PER_CHUNK));
    }
}
