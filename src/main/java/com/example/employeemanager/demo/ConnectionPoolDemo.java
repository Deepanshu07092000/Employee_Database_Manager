package com.example.employeemanager.demo;

import com.example.employeemanager.config.PoolInfo;
import com.zaxxer.hikari.HikariDataSource;
import java.io.PrintStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Shows how connections are borrowed from and returned to the HikariCP pool. */
public class ConnectionPoolDemo {

    private final HikariDataSource pool;
    private final PrintStream out;

    public ConnectionPoolDemo(HikariDataSource pool, PrintStream out) {
        this.pool = pool;
        this.out = out;
    }

    /** Prints pool settings and the current statistics. */
    public void printPoolInfo() {
        out.println("Pool name                 : " + pool.getPoolName());
        out.println("Maximum pool size         : " + pool.getMaximumPoolSize());
        out.println("Minimum idle connections  : " + pool.getMinimumIdle());
        out.println("Connection timeout (ms)   : " + pool.getConnectionTimeout());
        out.println("Idle timeout (ms)         : " + pool.getIdleTimeout());
        out.println("Current state             : " + PoolInfo.of(pool));
    }

    /** Borrows three connections, then returns them, printing the pool statistics at each step. */
    public void borrowAndReturn() {
        out.println("1) Before borrowing        : " + PoolInfo.of(pool));
        List<Connection> borrowed = new ArrayList<>();
        try {
            for (int i = 1; i <= 3; i++) {
                Connection c = pool.getConnection(); // lends an idle connection (or opens a new one up to the maximum)
                borrowed.add(c);
                out.println("2) Borrowed connection #" + i + "   : " + PoolInfo.of(pool)
                        + "   (object type: " + c.getClass().getSimpleName() + ")");
            }
        } catch (SQLException e) {
            out.println("Could not borrow a connection: " + e.getMessage());
        } finally {
            for (Connection c : borrowed) {
                try {
                    c.close(); // does NOT close the TCP connection; it goes back to the pool
                } catch (SQLException e) {
                    out.println("Could not return a connection: " + e.getMessage());
                }
            }
        }
        out.println("3) After close() on all 3  : " + PoolInfo.of(pool));
        out.println();
        out.println("The connection object is a pool proxy. Calling close() hands the physical connection back to the");
        out.println("pool, so 'active' drops and 'idle' rises. Forgetting close() would leak connections until the pool");
        out.println("is exhausted and callers wait 'connectionTimeout' ms, then fail. That is why every connection in");
        out.println("this project is opened with try-with-resources.");
    }
}
