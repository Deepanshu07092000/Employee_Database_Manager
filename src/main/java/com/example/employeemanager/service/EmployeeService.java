package com.example.employeemanager.service;

import com.example.employeemanager.model.BatchResult;
import com.example.employeemanager.model.CommitMode;
import com.example.employeemanager.model.Employee;
import com.example.employeemanager.model.EmployeeHistory;
import com.example.employeemanager.model.EmployeeSortColumn;
import com.example.employeemanager.model.SortDirection;
import java.math.BigDecimal;
import java.util.List;

/**
 * Business operations on employees. This layer validates input, decides where transaction boundaries are,
 * coordinates several DAOs and translates database failures into application exceptions.
 */
public interface EmployeeService {

    /** Validates and inserts an employee. @throws com.example.employeemanager.exception.DuplicateEmployeeException if the e-mail exists */
    Employee addEmployee(Employee employee);

    /** @throws com.example.employeemanager.exception.EmployeeNotFoundException if the id does not exist */
    Employee findById(long employeeId);

    /** @return one page of employees */
    List<Employee> findAll(EmployeeSortColumn sortColumn, SortDirection direction, int limit, int offset);

    /** @return total number of employees */
    long countAll();

    /** Updates name, e-mail and salary. @throws com.example.employeemanager.exception.EmployeeNotFoundException if the id does not exist */
    Employee updateEmployee(Employee employee);

    /** @throws com.example.employeemanager.exception.EmployeeNotFoundException if the id does not exist */
    void deleteEmployee(long employeeId);

    /** @return one page of the employees of a department */
    List<Employee> findByDepartment(int departmentId, EmployeeSortColumn sortColumn, SortDirection direction,
                                    int limit, int offset);

    /** @return number of employees in the department */
    long countByDepartment(int departmentId);

    /**
     * Moves one employee to another department and records the change in {@code employee_history}.
     * Both writes happen in ONE transaction on ONE connection: either both succeed or neither does.
     */
    Employee transferEmployee(long employeeId, int newDepartmentId, String remarks);

    /**
     * Moves every employee of one department to another, in a single transaction (all moved or none moved).
     *
     * @return number of employees moved
     */
    int transferDepartmentEmployees(int fromDepartmentId, int toDepartmentId, String remarks);

    /** @return the transfer history of one employee, newest first */
    List<EmployeeHistory> getHistory(long employeeId);

    /** @return the latest transfers across all employees */
    List<EmployeeHistory> getRecentHistory(int limit);

    /** Inserts many employees using JDBC batching. */
    BatchResult bulkInsert(List<Employee> employees, int batchSize, CommitMode commitMode);

    /**
     * Applies a percentage change to the salaries of all employees (or one department) using JDBC batching.
     *
     * @param departmentId  department to restrict to, or {@code null} for everybody
     * @param percentChange e.g. {@code 10} for +10 %, {@code -5} for -5 %; must be greater than -100
     */
    BatchResult bulkUpdateSalaries(Integer departmentId, BigDecimal percentChange, int batchSize, CommitMode commitMode);
}
