package com.example.employeemanager.service;

import com.example.employeemanager.model.Department;
import java.util.List;

/** Read access to departments. */
public interface DepartmentService {

    /** @return all departments ordered by name */
    List<Department> findAll();

    /**
     * @return the department
     * @throws com.example.employeemanager.exception.InvalidEmployeeDataException if it does not exist
     */
    Department getById(int departmentId);
}
