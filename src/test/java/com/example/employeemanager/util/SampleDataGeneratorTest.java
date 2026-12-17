package com.example.employeemanager.util;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.example.employeemanager.model.Employee;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SampleDataGeneratorTest {

    @Test
    void generatesTenThousandUniqueValidEmployees() {
        List<Employee> employees = SampleDataGenerator.generate(10_000, List.of(1, 2, 3), "tag");
        assertEquals(10_000, employees.size());
        Set<String> emails = new HashSet<>();
        EmployeeValidator validator = new EmployeeValidator();
        for (Employee e : employees) {
            emails.add(e.email());
            assertDoesNotThrow(() -> validator.validate(e));
        }
        assertEquals(10_000, emails.size(), "e-mail addresses must be unique");
    }
}
