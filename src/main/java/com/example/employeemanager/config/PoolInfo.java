package com.example.employeemanager.config;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;

/**
 * Point-in-time snapshot of the HikariCP pool, used to show how connections are borrowed and returned.
 *
 * @param active   connections currently lent out
 * @param idle     connections waiting in the pool
 * @param total    active + idle
 * @param waiting  threads blocked while waiting for a connection
 * @param maxSize  configured maximum pool size
 */
public record PoolInfo(int active, int idle, int total, int waiting, int maxSize) {

    /** Reads the live statistics from the pool's MXBean. */
    public static PoolInfo of(HikariDataSource pool) {
        HikariPoolMXBean bean = pool.getHikariPoolMXBean();
        return new PoolInfo(bean.getActiveConnections(), bean.getIdleConnections(), bean.getTotalConnections(),
                bean.getThreadsAwaitingConnection(), pool.getMaximumPoolSize());
    }

    @Override
    public String toString() {
        return "active=" + active + ", idle=" + idle + ", total=" + total
                + ", threadsWaiting=" + waiting + ", maxPoolSize=" + maxSize;
    }
}
