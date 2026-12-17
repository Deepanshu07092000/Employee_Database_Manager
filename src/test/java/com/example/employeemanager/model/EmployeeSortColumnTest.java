package com.example.employeemanager.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.example.employeemanager.exception.InvalidEmployeeDataException;
import org.junit.jupiter.api.Test;

class EmployeeSortColumnTest {

    @Test
    void acceptsAllowListedNamesCaseInsensitively() {
        assertEquals(EmployeeSortColumn.SALARY, EmployeeSortColumn.fromInput(" salary "));
        assertEquals("d.department_name", EmployeeSortColumn.fromInput("department").sql());
        assertEquals(SortDirection.DESC, SortDirection.fromInput("desc"));
    }

    @Test
    void rejectsAnythingThatIsNotOnTheAllowList() {
        assertThrows(InvalidEmployeeDataException.class, () -> EmployeeSortColumn.fromInput("salary; DROP TABLE employee"));
        assertThrows(InvalidEmployeeDataException.class, () -> EmployeeSortColumn.fromInput("1=1"));
        assertThrows(InvalidEmployeeDataException.class, () -> EmployeeSortColumn.fromInput(null));
        assertThrows(InvalidEmployeeDataException.class, () -> SortDirection.fromInput("ASC; --"));
    }
}
