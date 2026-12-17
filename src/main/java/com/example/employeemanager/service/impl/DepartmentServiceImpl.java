package com.example.employeemanager.service.impl;

import com.example.employeemanager.dao.DepartmentDao;
import com.example.employeemanager.exception.InvalidEmployeeDataException;
import com.example.employeemanager.jdbc.TransactionManager;
import com.example.employeemanager.model.Department;
import com.example.employeemanager.service.DepartmentService;
import java.util.List;

/** Default {@link DepartmentService}. */
public class DepartmentServiceImpl implements DepartmentService {

    private final TransactionManager transactions;
    private final DepartmentDao departmentDao;

    public DepartmentServiceImpl(TransactionManager transactions, DepartmentDao departmentDao) {
        this.transactions = transactions;
        this.departmentDao = departmentDao;
    }

    @Override
    public List<Department> findAll() {
        return transactions.read("listDepartments", departmentDao::findAll);
    }

    @Override
    public Department getById(int departmentId) {
        return transactions.read("findDepartment", c -> departmentDao.findById(c, departmentId))
                .orElseThrow(() -> new InvalidEmployeeDataException("Department not found with id: " + departmentId));
    }
}
