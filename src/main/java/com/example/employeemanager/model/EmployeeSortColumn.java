package com.example.employeemanager.model;

import com.example.employeemanager.exception.InvalidEmployeeDataException;
import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Allow-list of columns that employee listings may be sorted by.
 *
 * <p><b>Why this exists:</b> a {@code PreparedStatement} can bind <em>values</em> but never SQL identifiers
 * such as column names, so {@code ORDER BY ?} does not work. Whenever the sort column is chosen by the user, the
 * only safe approach is to map the input to a fixed set of known fragments, which is what this enum does.
 * User text is never appended to the query; only {@link #sql()} of a matching constant is.
 */
public enum EmployeeSortColumn {
    ID("e.employee_id"),
    FIRST_NAME("e.first_name"),
    LAST_NAME("e.last_name"),
    EMAIL("e.email"),
    SALARY("e.salary"),
    JOINING_DATE("e.joining_date"),
    DEPARTMENT("d.department_name");

    private final String sql;

    EmployeeSortColumn(String sql) {
        this.sql = sql;
    }

    /** @return the trusted SQL fragment for this column */
    public String sql() {
        return sql;
    }

    /** Parses user input against the allow-list; anything unknown (including SQL fragments) is rejected. */
    public static EmployeeSortColumn fromInput(String input) {
        if (input != null) {
            for (EmployeeSortColumn c : values()) {
                if (c.name().equalsIgnoreCase(input.trim())) {
                    return c;
                }
            }
        }
        throw new InvalidEmployeeDataException("Unknown sort column. Allowed: " + allowedValues());
    }

    /** @return comma separated list of the allowed names, for prompts and error messages */
    public static String allowedValues() {
        return Arrays.stream(values()).map(Enum::name).collect(Collectors.joining(", "));
    }
}
