package com.example.employeemanager.model;

import com.example.employeemanager.exception.InvalidEmployeeDataException;

/** Allow-listed sort directions. Only these constants can ever reach the SQL text. */
public enum SortDirection {
    ASC("ASC"),
    DESC("DESC");

    private final String sql;

    SortDirection(String sql) {
        this.sql = sql;
    }

    /** @return the SQL keyword; safe to concatenate because it comes from this enum, never from user input */
    public String sql() {
        return sql;
    }

    /** Parses user input against the allow-list. */
    public static SortDirection fromInput(String input) {
        if (input != null) {
            for (SortDirection d : values()) {
                if (d.name().equalsIgnoreCase(input.trim())) {
                    return d;
                }
            }
        }
        throw new InvalidEmployeeDataException("Unknown sort direction: use ASC or DESC");
    }
}
