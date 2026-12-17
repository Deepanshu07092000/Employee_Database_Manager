package com.example.employeemanager.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Creates the HikariCP connection pool.
 *
 * <p><b>Why a pool?</b> Opening a PostgreSQL connection costs a TCP handshake, authentication and a server
 * process; doing that for every query is slow. A pool keeps a few connections open and lends them out.
 * {@code connection.close()} on a pooled connection does <em>not</em> disconnect: it returns the connection
 * to the pool. That is why try-with-resources is used for every connection in this project.
 */
public final class DataSourceFactory {

    private static final Logger log = LoggerFactory.getLogger(DataSourceFactory.class);

    private DataSourceFactory() {
    }

    /**
     * Builds and starts a pool. Fails fast (with a {@code PoolInitializationException}) when the database is unreachable.
     *
     * @param config application configuration
     * @return a started pool; the caller owns it and must {@code close()} it on shutdown
     */
    public static HikariDataSource create(AppConfig config) {
        HikariConfig hikari = new HikariConfig();
        hikari.setPoolName("EmployeeManagerPool");
        hikari.setJdbcUrl(config.jdbcUrl());
        hikari.setUsername(config.dbUser());
        hikari.setPassword(config.dbPassword());

        hikari.setMaximumPoolSize(config.poolMaxSize());          // upper bound of open connections
        hikari.setMinimumIdle(Math.min(config.poolMinIdle(), config.poolMaxSize())); // connections kept ready
        hikari.setConnectionTimeout(config.poolConnectionTimeoutMs()); // wait time when the pool is exhausted
        hikari.setIdleTimeout(config.poolIdleTimeoutMs());        // idle connections above minimum are retired

        // Visible in pg_stat_activity, which helps when inspecting the database from the outside.
        hikari.addDataSourceProperty("ApplicationName", "employee-database-manager");

        log.info("Starting HikariCP pool: url={}, user={}, maxPoolSize={}, minIdle={}, connectionTimeoutMs={}, idleTimeoutMs={}",
                config.jdbcUrl(), config.dbUser(), hikari.getMaximumPoolSize(), hikari.getMinimumIdle(),
                hikari.getConnectionTimeout(), hikari.getIdleTimeout());
        return new HikariDataSource(hikari);
    }
}
