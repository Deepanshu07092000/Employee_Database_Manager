package com.example.employeemanager.jdbc;

import java.sql.Connection;

/** Converts JDBC isolation constants to readable names. */
public final class IsolationLevels {

    private IsolationLevels() {
    }

    public static String name(int level) {
        return switch (level) {
            case Connection.TRANSACTION_READ_UNCOMMITTED -> "READ_UNCOMMITTED";
            case Connection.TRANSACTION_READ_COMMITTED -> "READ_COMMITTED";
            case Connection.TRANSACTION_REPEATABLE_READ -> "REPEATABLE_READ";
            case Connection.TRANSACTION_SERIALIZABLE -> "SERIALIZABLE";
            case Connection.TRANSACTION_NONE -> "NONE";
            default -> "UNKNOWN(" + level + ")";
        };
    }
}
