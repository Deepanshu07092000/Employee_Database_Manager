package com.example.employeemanager.metadata;

import com.example.employeemanager.exception.InvalidEmployeeDataException;
import com.example.employeemanager.jdbc.IsolationLevels;
import com.example.employeemanager.jdbc.TransactionManager;
import com.example.employeemanager.util.TablePrinter;
import java.io.PrintStream;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Demonstrates the two JDBC metadata APIs.
 *
 * <ul>
 *   <li>{@link DatabaseMetaData} describes the <em>database and driver</em>: product, version, capabilities, tables,
 *       columns, keys and indexes.</li>
 *   <li>{@link ResultSetMetaData} describes <em>one query result</em>: how many columns it has and their names and types.
 *       This is how generic tools can print any result without knowing the query in advance.</li>
 * </ul>
 */
public class DatabaseMetadataService {

    private static final String SCHEMA = "public";
    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("[a-z][a-z0-9_]*");

    private final TransactionManager transactions;
    private final PrintStream out;

    public DatabaseMetadataService(TransactionManager transactions, PrintStream out) {
        this.transactions = transactions;
        this.out = out;
    }

    /** Prints product, driver, user and capability information using {@link DatabaseMetaData}. */
    public void printDatabaseInfo() {
        transactions.read("databaseInfo", c -> {
            DatabaseMetaData meta = c.getMetaData();
            out.println("Database product   : " + meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion());
            out.println("JDBC driver        : " + meta.getDriverName() + " " + meta.getDriverVersion());
            out.println("JDBC version       : " + meta.getJDBCMajorVersion() + "." + meta.getJDBCMinorVersion());
            out.println("URL                : " + meta.getURL());
            out.println("Connected user     : " + meta.getUserName());
            out.println("Default isolation  : " + IsolationLevels.name(meta.getDefaultTransactionIsolation()));
            out.println("Supports transactions : " + meta.supportsTransactions());
            out.println("Supports savepoints   : " + meta.supportsSavepoints());
            out.println("Supports batch updates: " + meta.supportsBatchUpdates());
            out.println("Isolation levels supported by the driver:");
            int[] levels = {Connection.TRANSACTION_READ_UNCOMMITTED, Connection.TRANSACTION_READ_COMMITTED,
                    Connection.TRANSACTION_REPEATABLE_READ, Connection.TRANSACTION_SERIALIZABLE};
            for (int level : levels) {
                out.println("  " + String.format("%-17s", IsolationLevels.name(level)) + meta.supportsTransactionIsolationLevel(level));
            }
            out.println("  (PostgreSQL treats READ_UNCOMMITTED exactly like READ_COMMITTED.)");
            return null;
        });
    }

    /** Lists the tables of the public schema with {@link DatabaseMetaData#getTables}. */
    public List<String> printTables() {
        return transactions.read("listTables", c -> {
            List<String> names = tableNames(c);
            List<List<String>> rows = new ArrayList<>();
            for (String name : names) {
                rows.add(List.of(name));
            }
            TablePrinter.print(out, List.of("TABLE_NAME"), rows);
            return names;
        });
    }

    /** Prints columns, primary key, foreign keys and indexes of one table. */
    public void printTableDetails(String table) {
        transactions.read("tableDetails", c -> {
            String name = requireKnownTable(c, table);
            DatabaseMetaData meta = c.getMetaData();

            out.println("Columns of " + name + ":");
            List<List<String>> columns = new ArrayList<>();
            try (ResultSet rs = meta.getColumns(null, SCHEMA, name, "%")) {
                while (rs.next()) {
                    columns.add(List.of(rs.getString("COLUMN_NAME"), rs.getString("TYPE_NAME"),
                            String.valueOf(rs.getInt("COLUMN_SIZE")),
                            rs.getInt("NULLABLE") == DatabaseMetaData.columnNoNulls ? "NO" : "YES",
                            String.valueOf(rs.getString("IS_AUTOINCREMENT"))));
                }
            }
            TablePrinter.print(out, List.of("COLUMN", "TYPE", "SIZE", "NULLABLE", "AUTO_INC"), columns);

            out.println();
            out.println("Primary key:");
            try (ResultSet rs = meta.getPrimaryKeys(null, SCHEMA, name)) {
                while (rs.next()) {
                    out.println("  " + rs.getString("PK_NAME") + " (" + rs.getString("COLUMN_NAME") + ")");
                }
            }

            out.println("Foreign keys:");
            try (ResultSet rs = meta.getImportedKeys(null, SCHEMA, name)) {
                boolean any = false;
                while (rs.next()) {
                    any = true;
                    out.println("  " + rs.getString("FK_NAME") + ": " + rs.getString("FKCOLUMN_NAME") + " -> "
                            + rs.getString("PKTABLE_NAME") + "(" + rs.getString("PKCOLUMN_NAME") + ")");
                }
                if (!any) {
                    out.println("  (none)");
                }
            }

            out.println("Indexes:");
            try (ResultSet rs = meta.getIndexInfo(null, SCHEMA, name, false, true)) {
                while (rs.next()) {
                    if (rs.getString("INDEX_NAME") != null) {
                        out.println("  " + rs.getString("INDEX_NAME") + " on " + rs.getString("COLUMN_NAME")
                                + (rs.getBoolean("NON_UNIQUE") ? "" : "  [UNIQUE]"));
                    }
                }
            }
            return null;
        });
    }

    /**
     * Runs {@code SELECT * FROM <table> LIMIT 5} and describes the result with {@link ResultSetMetaData}.
     * The table name is validated against the tables that really exist (an allow-list taken from the database itself)
     * because identifiers cannot be bound as parameters.
     */
    public void printResultSetMetadata(String table) {
        transactions.read("resultSetMetadata", c -> {
            String name = requireKnownTable(c, table);
            String sql = "SELECT * FROM " + name + " LIMIT 5"; // name was validated against the catalog
            try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
                ResultSetMetaData meta = rs.getMetaData();
                int count = meta.getColumnCount();
                out.println("Query: " + sql);
                out.println("Column count: " + count);
                List<List<String>> rows = new ArrayList<>();
                for (int i = 1; i <= count; i++) { // JDBC column indexes start at 1
                    rows.add(List.of(String.valueOf(i), meta.getColumnName(i), meta.getColumnTypeName(i),
                            meta.getColumnClassName(i), String.valueOf(meta.getPrecision(i)),
                            meta.isNullable(i) == ResultSetMetaData.columnNoNulls ? "NO" : "YES",
                            String.valueOf(meta.isAutoIncrement(i))));
                }
                TablePrinter.print(out, List.of("#", "NAME", "SQL_TYPE", "JAVA_CLASS", "PRECISION", "NULLABLE", "AUTO_INC"), rows);

                out.println();
                out.println("First rows, printed generically using only the metadata:");
                List<String> headers = new ArrayList<>();
                for (int i = 1; i <= count; i++) {
                    headers.add(meta.getColumnLabel(i));
                }
                List<List<String>> data = new ArrayList<>();
                while (rs.next()) {
                    List<String> row = new ArrayList<>();
                    for (int i = 1; i <= count; i++) {
                        row.add(String.valueOf(rs.getObject(i)));
                    }
                    data.add(row);
                }
                TablePrinter.print(out, headers, data);
            }
            return null;
        });
    }

    private List<String> tableNames(Connection c) throws SQLException {
        List<String> names = new ArrayList<>();
        try (ResultSet rs = c.getMetaData().getTables(null, SCHEMA, "%", new String[] {"TABLE"})) {
            while (rs.next()) {
                names.add(rs.getString("TABLE_NAME"));
            }
        }
        return names;
    }

    private String requireKnownTable(Connection c, String table) throws SQLException {
        String candidate = table == null ? "" : table.trim().toLowerCase();
        if (!SAFE_IDENTIFIER.matcher(candidate).matches() || !tableNames(c).contains(candidate)) {
            throw new InvalidEmployeeDataException("Unknown table: " + table);
        }
        return candidate;
    }
}
