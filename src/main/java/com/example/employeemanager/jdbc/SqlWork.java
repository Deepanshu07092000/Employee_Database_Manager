package com.example.employeemanager.jdbc;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * A unit of JDBC work that runs on a connection supplied by the {@link TransactionManager}.
 *
 * <p>It may throw {@link SQLException}; the transaction manager rolls back and translates it. Because the
 * <em>same</em> {@code Connection} is handed to every DAO call inside one {@code SqlWork}, all of those calls
 * take part in the same transaction.
 *
 * @param <T> result type
 */
@FunctionalInterface
public interface SqlWork<T> {
    T execute(Connection connection) throws SQLException;
}
