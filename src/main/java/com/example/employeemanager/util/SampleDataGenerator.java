package com.example.employeemanager.util;

import com.example.employeemanager.model.Employee;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Generates deterministic-looking but unique sample employees for the bulk insert demonstrations.
 *
 * <p>E-mail addresses embed a run tag, so running the bulk insert twice does not collide on the unique e-mail
 * constraint (unless a duplicate is injected on purpose).
 */
public final class SampleDataGenerator {

    private static final String[] FIRST_NAMES = {"Aarav", "Diya", "Rohan", "Meera", "Karthik", "Ananya", "Vikram",
            "Priya", "Arjun", "Sneha", "Rahul", "Kavya", "Nikhil", "Isha", "Siddharth", "Pooja"};
    private static final String[] LAST_NAMES = {"Sharma", "Iyer", "Reddy", "Nair", "Patel", "Gupta", "Menon", "Rao",
            "Kulkarni", "Joshi", "Singh", "Das", "Bose", "Shetty", "Verma", "Kapoor"};

    private SampleDataGenerator() {
    }

    /**
     * @param count         how many employees to generate
     * @param departmentIds department ids to spread the employees over (must not be empty)
     * @param runTag        short unique text embedded in every e-mail address
     * @return a new mutable list of valid employees
     */
    public static List<Employee> generate(int count, List<Integer> departmentIds, String runTag) {
        Random random = new Random(42);
        List<Employee> employees = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            String first = FIRST_NAMES[random.nextInt(FIRST_NAMES.length)];
            String last = LAST_NAMES[random.nextInt(LAST_NAMES.length)];
            String email = (first + "." + last + "." + runTag + "." + i + "@sample.example.com").toLowerCase();
            BigDecimal salary = BigDecimal.valueOf(30_000 + random.nextInt(120_000)).setScale(2);
            int departmentId = departmentIds.get(random.nextInt(departmentIds.size()));
            LocalDate joined = LocalDate.now().minusDays(random.nextInt(3_650));
            employees.add(Employee.create(first, last, email, salary, departmentId, joined));
        }
        return employees;
    }

    /** @return a short, mostly unique tag based on the current time (base 36) */
    public static String newRunTag() {
        return Long.toString(System.currentTimeMillis(), 36);
    }
}
