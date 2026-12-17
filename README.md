# Employee Database Manager

A console-based Employee Database Manager built with **Java 25, Maven, PostgreSQL, Core JDBC, HikariCP and Flyway**.
It is a learning-grade but professionally structured project: every JDBC concept (connections, `PreparedStatement`,
transactions, isolation levels, batching, metadata, pooling) is implemented in real code and can be demonstrated live from the menu.

> No Spring, no Hibernate, no JPA, no `JdbcTemplate`. All database access is hand-written Core JDBC.

---

## Table of contents

1. [Project overview](#1-project-overview)
2. [Problem statement](#2-problem-statement)
3. [Project objectives](#3-project-objectives)
4. [Features](#4-features)
5. [Technology stack](#5-technology-stack)
6. [Architecture](#6-architecture)
7. [Layer responsibilities](#7-layer-responsibilities)
8. [Package structure](#8-package-structure)
9. [Database schema](#9-database-schema)
10. [ER diagram](#10-er-diagram)
11. [Application workflow](#11-application-workflow)
12. [JDBC connection lifecycle](#12-jdbc-connection-lifecycle)
13. [HikariCP connection pooling](#13-hikaricp-connection-pooling)
14. [DAO pattern](#14-dao-pattern)
15. [CRUD workflow](#15-crud-workflow)
16. [Transaction management](#16-transaction-management)
17. [Transaction isolation and PostgreSQL behaviour](#17-transaction-isolation-and-postgresql-behaviour)
18. [Batch processing](#18-batch-processing)
19. [SQL injection prevention](#19-sql-injection-prevention)
20. [Exception translation](#20-exception-translation)
21. [Database metadata](#21-database-metadata)
22. [Flyway migration process](#22-flyway-migration-process)
23. [Docker basics](#23-docker-basics)
24. [Docker Compose configuration](#24-docker-compose-configuration)
25. [Prerequisites](#25-prerequisites)
26. [Environment configuration](#26-environment-configuration)
27. [Database startup commands](#27-database-startup-commands)
28. [Maven build commands](#28-maven-build-commands)
29. [Application execution commands](#29-application-execution-commands)
30. [Testing instructions](#30-testing-instructions)
31. [Sample console output](#31-sample-console-output)
32. [SQL queries to verify data](#32-sql-queries-to-verify-data)
33. [Troubleshooting](#33-troubleshooting)
34. [Design decisions](#34-design-decisions)
35. [Future enhancements](#35-future-enhancements)

Quick start (details in sections 25-29):

```bash
cp .env.example .env          # then edit the two passwords
docker compose up -d          # start PostgreSQL (healthy in ~10 s)
mvn clean test                # unit + PostgreSQL integration tests
mvn clean package             # builds target/employee-database-manager.jar (+ target/lib)
mvn exec:java                 # run the console application
```

---

## 1. Project overview

Employee Database Manager is an interactive console program for managing employees and departments stored in PostgreSQL.
Besides normal CRUD it contains hands-on demonstrations of the JDBC topics most often asked about in interviews:
transactions and savepoints, isolation levels (with two live connections), batch processing, connection pooling,
`DatabaseMetaData`/`ResultSetMetaData`, and SQL-injection prevention.

## 2. Problem statement

Many JDBC tutorials show a single `Statement` in `main()`. Real systems need more: pooled connections, atomic multi-step
operations, safe handling of user input, efficient bulk loading, versioned schemas, meaningful errors and logs. This project
shows how those concerns fit together in one small, readable code base, without hiding anything behind a framework.

## 3. Project objectives

- Implement every database operation with Core JDBC and `PreparedStatement`.
- Keep a clean layered architecture with the DAO pattern and a service layer that owns transaction boundaries.
- Show correct resource management (try-with-resources, pool-friendly connection handling).
- Demonstrate PostgreSQL-specific transaction behaviour (aborted transactions, serialization failures, retries).
- Provide a reproducible environment (Docker Compose, Flyway, environment-based credentials) and real PostgreSQL tests.

## 4. Features

| # | Feature | Where |
|---|---------|-------|
| 1 | Add an employee | menu 1 |
| 2 | View all employees (sorting + paging) | menu 2 |
| 3 | Find an employee by ID | menu 3 |
| 4 | Update employee information | menu 4 |
| 5 | Delete an employee | menu 5 |
| 6 | Search employees by department | menu 6 |
| 7 | Transfer employees between departments (one or a whole department) + history | menu 7 |
| 8 | Bulk insert (10,000 samples, configurable batch size, two commit modes) | menu 8 |
| 9 | Bulk salary update (percentage, optional department) | menu 9 |
| 10 | Database metadata (`DatabaseMetaData`, `ResultSetMetaData`) | menu 10 |
| 11 | Transaction management demos (commit, rollback, savepoint, atomic transfer) | menu 11 |
| 12 | Transaction isolation demos with two connections | menu 12 |
| 13 | Connection pool information and borrow/return demo | menu 13 |
| 14 | SQL injection demonstration | menu 14 |
| 15 | `DriverManager` vs `DataSource`; `executeQuery` / `executeUpdate` / `execute` | menu 15 |

## 5. Technology stack

| Technology | Version | Purpose |
|-----------|---------|---------|
| Java | 25 | language/runtime (records, switch expressions, text blocks) |
| Apache Maven | 3.9+ | build |
| PostgreSQL | 17 (Docker image `postgres:17-alpine`) | database |
| PostgreSQL JDBC driver | 42.7.7 | JDBC implementation |
| HikariCP | 6.3.0 | connection pool |
| Flyway (core + postgresql) | 11.8.2 | schema migrations |
| SLF4J + Logback | 2.0.17 / 1.5.18 | logging |
| JUnit Jupiter | 5.12.2 | tests |
| Mockito | 5.20.0 | mocks in unit tests |
| Docker + Compose | any recent | PostgreSQL and optional app container |

## 6. Architecture

```mermaid
flowchart TB
    User([User at console]) --> UI

    subgraph APP[Java application]
        UI[Presentation layer<br/>ConsoleMenu, ConsoleInput]
        SVC[Service layer<br/>EmployeeService, DepartmentService<br/>BatchProcessor]
        TM[JDBC infrastructure<br/>TransactionManager]
        DAO[DAO layer<br/>EmployeeDao, DepartmentDao, EmployeeHistoryDao<br/>Jdbc* implementations]
        MODEL[(Model<br/>Employee, Department, EmployeeHistory)]
        META[Metadata layer<br/>DatabaseMetadataService]
        DEMO[Demos<br/>isolation, transactions, pool, injection]
        CFG[Configuration layer<br/>AppConfig, DataSourceFactory, DatabaseInitializer]
        EXC[Exception layer<br/>custom exceptions + DatabaseExceptionTranslator]
        UTIL[Utility layer<br/>EmployeeValidator, SampleDataGenerator, TablePrinter]
    end

    UI --> SVC
    UI --> META
    UI --> DEMO
    SVC --> TM
    SVC --> DAO
    SVC --> UTIL
    TM --> EXC
    DAO --> MODEL
    TM -->|borrow / return connection| POOL[HikariCP pool]
    META --> TM
    DEMO --> TM
    CFG --> POOL
    CFG -->|Flyway migrate at startup| DB[(PostgreSQL)]
    POOL --> DB
```

## 7. Layer responsibilities

| Layer | Package | Responsibility | Must NOT |
|------|---------|----------------|----------|
| Presentation | `presentation` | read input, call services, print results, show friendly errors | contain SQL or business rules |
| Service | `service`, `service.impl` | validation, business rules, **transaction boundaries**, coordinating several DAOs | use `PreparedStatement` directly |
| JDBC infrastructure | `jdbc` | borrow connection, begin/commit/rollback, restore settings, retry on conflicts | know about employees |
| DAO | `dao`, `dao.impl` | SQL and JDBC only (one connection passed in per call) | decide commit/rollback |
| Model | `model` | immutable records and small enums (`CommitMode`, allow-listed sort columns) | contain logic that touches the DB |
| Configuration | `config` | environment settings, HikariCP, Flyway | log secrets |
| Exception | `exception` | custom exceptions and SQLState translation | swallow the original cause |
| Utility | `util` | validation, `.env` loader, sample data, table printing | |
| Metadata | `metadata` | `DatabaseMetaData` / `ResultSetMetaData` demonstrations | |
| Demo | `demo` | runnable explanations of pooling, transactions, isolation, injection | |

## 8. Package structure

```
employee-database-manager/
├── pom.xml
├── Dockerfile
├── docker-compose.yml
├── .env.example
├── .gitignore  .gitattributes  .dockerignore
├── LICENSE
├── README.md
├── docker/postgres/init/01-create-app-user.sh      # creates the dedicated DB user + databases
└── src/
    ├── main/
    │   ├── java/com/example/employeemanager/
    │   │   ├── Main.java                            # entry point
    │   │   ├── ApplicationContext.java              # composition root (manual dependency injection)
    │   │   ├── config/        AppConfig, DataSourceFactory, DatabaseInitializer, PoolInfo
    │   │   ├── model/         Employee, Department, EmployeeHistory, BatchResult, CommitMode,
    │   │   │                  EmployeeSortColumn, SortDirection
    │   │   ├── dao/           EmployeeDao, DepartmentDao, EmployeeHistoryDao
    │   │   │   └── impl/      JdbcEmployeeDao, JdbcDepartmentDao, JdbcEmployeeHistoryDao
    │   │   ├── jdbc/          TransactionManager, SqlWork, IsolationLevels
    │   │   ├── service/       EmployeeService, DepartmentService, BatchProcessor
    │   │   │   └── impl/      EmployeeServiceImpl, DepartmentServiceImpl
    │   │   ├── exception/     5 required exceptions + EmployeeManagerException, ConfigurationException,
    │   │   │                  DatabaseExceptionTranslator
    │   │   ├── util/          EmployeeValidator, SampleDataGenerator, TablePrinter, DotEnvLoader
    │   │   ├── metadata/      DatabaseMetadataService
    │   │   ├── demo/          TransactionIsolationDemo, TransactionManagementDemo, ConnectionPoolDemo,
    │   │   │                  SqlInjectionDemo, JdbcApiDemo, DemoSuite, DemoData
    │   │   └── presentation/  ConsoleMenu, ConsoleInput
    │   └── resources/
    │       ├── db/migration/  V1 ... V5 Flyway scripts
    │       └── logback.xml
    └── test/java/com/example/employeemanager/   # unit tests + PostgreSQL integration tests
```

## 9. Database schema

**department**

| Column | Type | Notes |
|--------|------|-------|
| department_id | INTEGER, identity | primary key `pk_department` |
| department_name | VARCHAR(100) NOT NULL | unique `uq_department_name` |
| location | VARCHAR(100) | |
| created_at | TIMESTAMPTZ NOT NULL | default `CURRENT_TIMESTAMP` |

**employee**

| Column | Type | Notes |
|--------|------|-------|
| employee_id | BIGINT, identity | primary key `pk_employee` |
| first_name, last_name | VARCHAR(100) NOT NULL | |
| email | VARCHAR(255) NOT NULL | unique `uq_employee_email` (stored in lower case) |
| salary | NUMERIC(12,2) NOT NULL | `ck_employee_salary_non_negative` CHECK (salary >= 0) |
| department_id | INTEGER NOT NULL | FK `fk_employee_department` (ON DELETE RESTRICT) |
| joining_date | DATE NOT NULL | default `CURRENT_DATE` |
| created_at, updated_at | TIMESTAMPTZ NOT NULL | |

**employee_history** (audit trail of transfers)

| Column | Type | Notes |
|--------|------|-------|
| history_id | BIGINT, identity | primary key |
| employee_id | BIGINT NOT NULL | FK, `ON DELETE CASCADE` (history disappears with the employee) |
| old_department_id | INTEGER | FK |
| new_department_id | INTEGER NOT NULL | FK; CHECK old <> new |
| changed_at | TIMESTAMPTZ NOT NULL | |
| remarks | VARCHAR(500) | |

Indexes (V4): `department_id`, `last_name`, `salary`, `joining_date` on `employee`; `employee_id` and `changed_at DESC` on
`employee_history`. PostgreSQL does **not** index foreign keys automatically, so they are added explicitly.

## 10. ER diagram

```mermaid
erDiagram
    DEPARTMENT ||--o{ EMPLOYEE : "employs"
    EMPLOYEE ||--o{ EMPLOYEE_HISTORY : "has transfers"
    DEPARTMENT ||--o{ EMPLOYEE_HISTORY : "old / new department"

    DEPARTMENT {
        int department_id PK
        varchar department_name UK
        varchar location
        timestamptz created_at
    }
    EMPLOYEE {
        bigint employee_id PK
        varchar first_name
        varchar last_name
        varchar email UK
        numeric salary "CHECK >= 0"
        int department_id FK
        date joining_date
        timestamptz created_at
        timestamptz updated_at
    }
    EMPLOYEE_HISTORY {
        bigint history_id PK
        bigint employee_id FK
        int old_department_id FK
        int new_department_id FK
        timestamptz changed_at
        varchar remarks
    }
```

## 11. Application workflow

1. `Main` loads `AppConfig` (environment variables, then `.env`, then defaults). No password means a clear error and exit code 2.
2. `DataSourceFactory` starts the HikariCP pool (fails fast if PostgreSQL is unreachable, exit code 1).
3. `DatabaseInitializer` runs Flyway; pending migrations are applied.
4. `ApplicationContext` wires DAOs, services, demos and the menu (plain constructor injection).
5. `ConsoleMenu` loops: read choice, call a service, print the result. Application exceptions become readable messages; the loop continues.
6. On exit (or end of input) the pool is closed and a shutdown line is logged.

## 12. JDBC connection lifecycle

```mermaid
sequenceDiagram
    participant S as Service
    participant TM as TransactionManager
    participant P as HikariCP pool
    participant D as DAO
    participant DB as PostgreSQL

    S->>TM: inTransaction("op", work)
    TM->>P: getConnection()
    P-->>TM: pooled Connection (proxy)
    TM->>TM: remember autoCommit + isolation
    TM->>DB: setAutoCommit(false) [begin]
    TM->>D: work.execute(connection)
    D->>DB: PreparedStatement.executeQuery/Update
    DB-->>D: ResultSet / update count
    alt work succeeded
        TM->>DB: commit()
    else any exception
        TM->>DB: rollback()
    end
    TM->>TM: restore autoCommit + isolation
    TM->>P: connection.close() (try-with-resources) returns it to the pool
```

Rules used everywhere: connections, statements and result sets are opened in **try-with-resources**; `close()` on a pooled
connection returns it to the pool; DAOs never close the connection they are given.

## 13. HikariCP connection pooling

Opening a PostgreSQL connection costs a TCP handshake, authentication and a server process. A pool keeps a few connections open
and lends them out. Configured in `DataSourceFactory`:

| Setting | Default | Meaning |
|---------|---------|---------|
| `maximumPoolSize` (`DB_POOL_MAX_SIZE`) | 10 | hard limit of open connections |
| `minimumIdle` (`DB_POOL_MIN_IDLE`) | 2 | connections kept ready |
| `connectionTimeout` (`DB_POOL_CONNECTION_TIMEOUT_MS`) | 10000 | how long a caller waits when all connections are busy |
| `idleTimeout` (`DB_POOL_IDLE_TIMEOUT_MS`) | 600000 | idle connections above the minimum are retired |
| pool shutdown | `HikariDataSource.close()` in `ApplicationContext.close()` | closes all physical connections |

Menu option **13** prints the live statistics (`HikariPoolMXBean`) and borrows three connections to show `active`/`idle`
changing, then returns them. Menu **15 > 1** compares `DriverManager` (new physical connection each time, ~tens of ms) with the pool (~0.2 ms).

## 14. DAO pattern

A DAO hides SQL behind an interface so the rest of the application deals with objects, not result sets.

```java
public interface EmployeeDao {
    Employee insert(Connection connection, Employee employee) throws SQLException;
    Optional<Employee> findById(Connection connection, long employeeId) throws SQLException;
    int updateDepartment(Connection connection, long employeeId, int newDepartmentId) throws SQLException;
    ...
}
```

Design choice: **every DAO method receives the `Connection`**. The service decides which transaction a call belongs to. Because
the same `Connection` object is passed to the employee DAO and the history DAO, both statements are in one transaction.
DAOs throw `SQLException`; the service layer translates it (section 20).

## 15. CRUD workflow

```mermaid
flowchart LR
    A[Console input] --> B[ConsoleMenu]
    B --> C[EmployeeService<br/>validate + normalise]
    C -->|invalid| X[InvalidEmployeeDataException<br/>shown to user]
    C --> D[TransactionManager.inTransaction]
    D --> E[Borrow connection<br/>setAutoCommit false]
    E --> F[JdbcEmployeeDao<br/>PreparedStatement]
    F --> G[(PostgreSQL)]
    G -->|ok| H[commit + return Employee]
    G -->|SQLException| I[rollback + translate]
    I --> J[DuplicateEmployeeException /<br/>InvalidEmployeeDataException / ...]
    H --> B
    J --> B
    B --> K[Print table or message]
```

Reads use `TransactionManager.read` (auto-commit, no transaction needed). Writes always use `inTransaction`.
Update deliberately does **not** change the department; use a transfer so the change is audited.

## 16. Transaction management

A transaction groups statements so they succeed or fail together. `TransactionManager` implements the standard JDBC recipe once:

```java
connection.setAutoCommit(false);                 // begin
connection.setTransactionIsolation(level);       // optional, before the first statement
T result = work.execute(connection);             // all DAO calls share this connection
connection.commit();                             // success
// catch: connection.rollback();                 // failure
// finally: restore autoCommit + isolation, then close() returns it to the pool
```

**Department transfer** (`EmployeeServiceImpl.transferEmployee`):

```mermaid
flowchart TD
    S([transferEmployee]) --> B[Borrow connection, setAutoCommit false]
    B --> L["SELECT department_id ... FOR UPDATE<br/>(lock the employee row)"]
    L -->|not found| NF[EmployeeNotFoundException] --> RB
    L --> U["UPDATE employee SET department_id = ?"]
    U -->|FK violation etc.| RB
    U --> H["INSERT INTO employee_history ..."]
    H -->|fails| RB[rollback BOTH writes]
    H --> C[commit BOTH writes]
    RB --> R([exception to caller])
    C --> OK([updated Employee])
```

Savepoints (menu 11 > 4): `setSavepoint()` marks a point inside a transaction; `rollback(savepoint)` undoes only the later work.
This matters on PostgreSQL because after any failed statement the whole transaction is marked aborted ("current transaction is
aborted, commands ignored until end of transaction block"). A savepoint is the only way to recover without losing earlier work.

Menu 11 also demonstrates a transfer that succeeds, and one whose second step fails so the first step is rolled back, and prints proof.

## 17. Transaction isolation and PostgreSQL behaviour

`TransactionIsolationDemo` opens **two connections, A and B**, and interleaves their steps from one thread so the output is deterministic.

| PostgreSQL level | What a transaction sees | Notes |
|------------------|-------------------------|-------|
| READ UNCOMMITTED | same as READ COMMITTED | PostgreSQL never allows dirty reads |
| **READ COMMITTED** (default) | each *statement* sees data committed before it started | non-repeatable reads possible |
| **REPEATABLE READ** | one snapshot for the whole transaction | no non-repeatable or phantom reads; updating a row changed since the snapshot fails with `40001` |
| **SERIALIZABLE** | as REPEATABLE READ, plus detection of dangerous read/write patterns | prevents write skew; may fail with `40001` |

What each demo proves (this is real output of the project, see section 31):

1. **READ COMMITTED**: A reads salary 50000; B updates and commits; A reads again and sees 51000 (non-repeatable read).
2. **REPEATABLE READ**: A keeps reading 50000 after B's commit. When A tries to update the row B changed, PostgreSQL raises
   SQLState `40001` ("could not serialize access due to concurrent update"). The transaction is rolled back and **run again from the start**.
3. **Write skew**: business rule "total of two salaries stays >= 100". Both transactions read total 200 and each lowers its own row to 10.
   Under REPEATABLE READ both commit and the rule breaks (total 20). Under SERIALIZABLE one transaction fails with `40001`; the retry re-checks the rule and refuses.

**Serialization failures and safe retries**

- `40001` (serialization_failure) and `40P01` (deadlock_detected) mean *"your work was fine, but it conflicted with a concurrent transaction"*.
  They are expected under REPEATABLE READ / SERIALIZABLE and are not bugs.
- The correct response is to roll back and **re-run the entire transaction** (including its reads), because the old reads are stale.
  `TransactionManager.inTransactionWithRetry(operation, isolation, maxAttempts, work)` does exactly that with a small back-off.
- Retrying is safe only if the transaction has **no side effects outside the database** (no e-mails, no in-memory counters), because it can execute several times.
- Keep SERIALIZABLE/REPEATABLE READ transactions short to reduce conflicts, and always cap the number of attempts.
- `setTransactionIsolation` must be called before the first statement of a transaction; `TransactionManager` restores the previous level afterwards.

## 18. Batch processing

Implemented in `JdbcEmployeeDao` (`addBatch`, `executeBatch`, `clearBatch`, `BatchUpdateException`) and orchestrated by `BatchProcessor`.

```mermaid
flowchart TD
    A[List of items + batchSize + CommitMode] --> B[Borrow connection<br/>setAutoCommit false]
    B --> C{More items?}
    C -->|yes| D[Take next chunk of batchSize]
    D --> E["DAO: addBatch() per item<br/>executeBatch() once"]
    E -->|success| F{CommitMode}
    F -->|PER_CHUNK| G[commit this chunk] --> C
    F -->|ALL_OR_NOTHING| C
    E -->|BatchUpdateException| H[rollback]
    H --> I{CommitMode}
    I -->|PER_CHUNK| J[record failed chunk, continue] --> C
    I -->|ALL_OR_NOTHING| K[throw translated exception<br/>nothing committed]
    C -->|no| L{CommitMode}
    L -->|ALL_OR_NOTHING| M[single commit]
    L -->|PER_CHUNK| N[done]
    M --> O[BatchResult statistics]
    N --> O
```

- **Volume**: menu 8 inserts 10,000 generated employees (about one second locally with chunks of 500).
- **Configurable**: batch size (`BATCH_SIZE`, or typed in the menu) and commit mode.
- **Counts**: `executeBatch()` returns one count per statement; `BatchResult` reports submitted/succeeded/failed items, rows affected, chunks committed/failed, elapsed time.
- **Bulk salary update** multiplies salaries *in SQL* (`salary = ROUND(salary * ?, 2)`) so it cannot overwrite a concurrent change with a stale value.

**Commit every chunk vs. commit the complete batch**

| | PER_CHUNK | ALL_OR_NOTHING |
|---|-----------|----------------|
| Commits | after every chunk | once at the end |
| On failure | only the failing chunk is lost; earlier chunks stay | everything is rolled back |
| Result | possibly partial: you must know what was loaded | data is either complete or untouched |
| Locks / undo space | short transactions, small footprint | one long transaction holds locks and bloats the transaction for the whole run |
| Best for | large imports that can be resumed or de-duplicated | small/medium loads that must be atomic |

Tip: try menu 8 with "inject duplicate" under both modes and compare the result.
The PostgreSQL driver option `reWriteBatchedInserts=true` can speed up inserts further, but then `executeBatch()` reports `SUCCESS_NO_INFO` (-2) instead of exact counts; `BatchProcessor` handles both.

## 19. SQL injection prevention

1. **`PreparedStatement` for every value.** The SQL text is sent with `?` placeholders and the values travel separately, so input can never change the query structure.
2. **Allow-listed dynamic sorting.** Identifiers (column names) cannot be bound as parameters. `EmployeeSortColumn` and `SortDirection` are enums; user text is *matched against* the enum, and only the enum's own fixed SQL fragment is appended.
3. **Input validation** (`EmployeeValidator`): lengths, e-mail format, non-negative salary, dates. It gives friendly messages but is not the injection defence.
4. **Least-privilege database user.** The application connects as `emp_app`, a non-superuser created by `docker/postgres/init/01-create-app-user.sh`.
5. **No hardcoded credentials.** Everything comes from environment variables / `.env` (git-ignored); `AppConfig.toString()` masks the password.

Menu **14** runs the demonstration: the input `' OR '1'='1` returns all 8 departments through string concatenation, and 0 rows through a `PreparedStatement`.
The destructive payload (`x'; DROP TABLE employee; --`) is only displayed, never executed.
The metadata demo validates table names against the catalog before concatenating them, for the same reason.

## 20. Exception translation

DAOs throw `SQLException`. `DatabaseExceptionTranslator` converts it using the **SQLState** code, always keeping the original as the cause:

| SQLState | Meaning | Becomes |
|----------|---------|---------|
| 23505 | unique violation | `DuplicateEmployeeException` (e-mail constraint) / `DatabaseOperationException` |
| 23503 | foreign key violation | `InvalidEmployeeDataException` |
| 23514 | check violation | `InvalidEmployeeDataException` |
| 23502 | not-null violation | `InvalidEmployeeDataException` |
| 40001 / 40P01 | serialization failure / deadlock | `TransactionException` with `isRetryable() == true` |
| anything else | | `DatabaseOperationException` (SQLState exposed) |

Also: `EmployeeNotFoundException` (unknown id). All are unchecked and extend `EmployeeManagerException`.

## 21. Database metadata

`DatabaseMetadataService` (menu 10):

- `DatabaseMetaData`: product/driver versions, URL, user, default isolation, capability flags, `getTables`, `getColumns`, `getPrimaryKeys`, `getImportedKeys`, `getIndexInfo`.
- `ResultSetMetaData`: column count, names, SQL types, Java classes, precision, nullability, auto-increment, and a generic table printer driven only by the metadata.

## 22. Flyway migration process

Scripts in `src/main/resources/db/migration/` are applied in version order at every startup by `DatabaseInitializer`:

| Script | Content |
|--------|---------|
| `V1__create_department_table.sql` | department table |
| `V2__create_employee_table.sql` | employee table with constraints |
| `V3__create_employee_history_table.sql` | audit table |
| `V4__add_employee_indexes.sql` | indexes |
| `V5__insert_initial_departments.sql` | 8 reference departments |

Flyway stores applied versions and checksums in `flyway_schema_history`. Never edit an applied script: add `V6__...sql` instead.
The application user owns the database, so it may create the schema.

## 23. Docker basics

- An **image** is a packaged filesystem (here `postgres:17-alpine`); a **container** is a running instance.
- A **volume** keeps data after the container is removed (`employee_pgdata`).
- **Port mapping** `5432:5432` exposes the container's PostgreSQL on your machine.
- The official image runs every script in `/docker-entrypoint-initdb.d` **once**, when the data directory is empty. If you change the init script or the passwords in `.env` after the first start, run `docker compose down -v` to recreate the volume (this deletes the data).

## 24. Docker Compose configuration

`docker-compose.yml` defines:

- `postgres`: PostgreSQL 17, persistent volume, port `${DB_PORT:-5432}:5432`, health check (`pg_isready`), init script that creates the dedicated user `emp_app` and the databases `employee_db` and `employee_db_test`.
- `app` (profile `app`): the Java application built from the `Dockerfile` (multi-stage: Maven + JDK 25 build, JRE 25 runtime, non-root user). It waits for the database health check.

**Scenario 1: Java on your machine, PostgreSQL in Docker** (`.env`)

```
DB_HOST=localhost
DB_PORT=5432          # the published host port
```

**Scenario 2: Java and PostgreSQL both in Docker Compose**

```bash
docker compose --profile app run --rm app
```

Compose overrides `DB_HOST=postgres` and `DB_PORT=5432` for the container: inside the Compose network the database is reached by its **service name** and its **internal** port, not `localhost` and not the published port.

## 25. Prerequisites

- JDK **25** (`java -version` must say 25)
- Maven **3.9+** (IntelliJ's bundled Maven also works)
- Docker Desktop / Docker Engine with Compose v2
- Free port 5432 (or set another `DB_PORT` in `.env`)

## 26. Environment configuration

```bash
cp .env.example .env        # Windows PowerShell: Copy-Item .env.example .env
```

Edit `.env`: set `POSTGRES_SUPERUSER_PASSWORD` and `DB_PASSWORD`. `.env` is ignored by Git and by Docker builds.

| Variable | Default | Used by |
|----------|---------|---------|
| `POSTGRES_SUPERUSER`, `POSTGRES_SUPERUSER_PASSWORD` | `postgres`, (required) | container administration only |
| `DB_NAME`, `DB_USER`, `DB_PASSWORD` | `employee_db`, `emp_app`, (required) | application user and database |
| `TEST_DB_NAME` | `employee_db_test` | integration tests (**tables of this DB are wiped by tests**) |
| `DB_HOST`, `DB_PORT` | `localhost`, `5432` | where the application connects |
| `DB_POOL_*`, `BATCH_SIZE` | see section 13 | tuning |
| `CONSOLE_LOG_LEVEL`, `APP_LOG_LEVEL` | `OFF`, `INFO` | logging |

Resolution order inside the application: real environment variable, then `.env` in the working directory, then default.

## 27. Database startup commands

```bash
docker compose up -d                 # start PostgreSQL
docker compose ps                    # STATUS should become "healthy"
docker compose logs -f postgres      # watch start-up (Ctrl+C to leave)
docker compose stop                  # stop, keep data
docker compose down                  # remove container, keep data volume
docker compose down -v               # remove container AND data (fresh start)
```

## 28. Maven build commands

```bash
mvn clean test          # compile and run all tests (needs the database from section 27 for the integration tests)
mvn clean package       # tests + target/employee-database-manager.jar and target/lib/*.jar
mvn clean package -DskipTests
```

## 29. Application execution commands

```bash
mvn exec:java                                           # easiest; works from the project directory
java -jar target/employee-database-manager.jar          # after mvn package (keep target/lib next to the jar)
docker compose --profile app run --rm app               # fully containerised (Scenario 2)
```

Run these from the project root so `.env` is found.

### Running in IntelliJ IDEA

1. **File > Open** and select the project folder (the one containing `pom.xml`); trust the project; let Maven import finish.
2. **File > Project Structure > Project**: set SDK to JDK 25 and Language level to 25.
3. Copy `.env.example` to `.env` and set the passwords (the app reads `.env` from the working directory).
4. Start the database: `docker compose up -d` (IntelliJ terminal).
5. Open `Main.java`, click the green arrow next to `main`, **Run 'Main.main()'**. Make sure **Run > Edit Configurations > Working directory** is the project root. The menu appears in the Run window; click inside it and type your choice.
6. Tests: right-click `src/test/java` > **Run 'All Tests'**, or use the Maven tool window: *Lifecycle > test*.

Logs are written to `logs/employee-manager.log` (nothing is printed to the console by default; set `CONSOLE_LOG_LEVEL=INFO` to see logs on screen).

## 30. Testing instructions

```bash
docker compose up -d
mvn clean test
```

| Kind | Classes | Needs DB |
|------|---------|----------|
| Unit (Mockito) | `EmployeeServiceImplTest`, `TransactionManagerTest`, `BatchProcessorTest` | no |
| Unit | `EmployeeValidatorTest`, `DatabaseExceptionTranslatorTest`, `AppConfigTest`, `DotEnvLoaderTest`, `EmployeeSortColumnTest`, `SampleDataGeneratorTest` | no |
| Integration (real PostgreSQL) | `EmployeeCrudIntegrationTest`, `TransferTransactionIntegrationTest`, `BatchProcessingIntegrationTest`, `MigrationIntegrationTest`, `DemoIntegrationTest` | yes |

What is covered: CRUD, business validation, employee not found, duplicate employee, transaction rollback (mocked and real), batch processing
(10,000 rows, per-chunk and all-or-nothing failure), exception translation (SQLState codes produced by real constraint violations),
isolation behaviour (non-repeatable read, snapshot, 40001, write skew), savepoints and SQL injection.

H2 is intentionally **not** used: its isolation, SQLState and constraint behaviour differ from PostgreSQL. The integration tests use the `TEST_DB_NAME`
database (`employee_db_test`) of the same PostgreSQL server and wipe its tables before each test, so they never touch your application data.
If PostgreSQL is unreachable the integration tests are **skipped** with the reason printed; set `TEST_REQUIRE_DB=true` to make that a failure.

## 31. Sample console output

Captured from a real run (PostgreSQL 16 on JDK 25; the demo rows are removed automatically).

```
=============================================
        EMPLOYEE DATABASE MANAGER
=============================================
--- MAIN MENU ---
 1. Add an employee
 ...
Choose an option: 6
Employees in department 2: 1
ID | NAME     | EMAIL                | SALARY   | DEPARTMENT      | JOINED
---+----------+----------------------+----------+-----------------+-----------
1  | Asha Rao | asha.rao@example.com | 70000.00 | Human Resources | 2026-12-16
```

Bulk insert with an injected duplicate, `PER_CHUNK`, batch size 10:

```
Bulk insert of employees
  Commit mode      : PER_CHUNK
  Batch size       : 10
  Items submitted  : 100
  Items succeeded  : 90
  Items failed     : 10
  Chunks committed : 9
  Chunks failed    : 1
  ! Chunk 6 (items 51-60) rolled back: Batch entry 0 INSERT INTO employee (...) [BatchUpdateException, SQLState=23505]
```

Failed transfer (transaction demo):

```
Step 1 OK: UPDATE employee moved the row to department 1 (still uncommitted)
Step 2: INSERT employee_history with a non-existent department (999999) ...
Step 2 FAILED -> InvalidEmployeeDataException: Referenced record does not exist or is still in use (constraint fk_history_new_department)
The TransactionManager called rollback() on the shared connection.
Employee department after the failure: 7  (unchanged: step 1 was rolled back too)
```

Isolation demo (excerpt):

```
--- Run 1: REPEATABLE READ ---
  [A] lowered its row to 10 and COMMITTED
  [B] lowered its row to 10 and COMMITTED
  Final total salary: 20.00   <-- RULE VIOLATED (write skew went undetected)
--- Run 2: SERIALIZABLE ---
  [A] lowered its row to 10 and COMMITTED
  [B] FAILED with SQLState 40001 (serialization failure): ERROR: could not serialize access due to read/write dependencies among transactions
  [retry] total was seen as 110.00; the retried transaction refused to lower its row, because the rule would break
```

Connection pool demo:

```
1) Before borrowing        : active=0, idle=2, total=2, threadsWaiting=0, maxPoolSize=10
2) Borrowed connection #3   : active=3, idle=0, total=3, threadsWaiting=0, maxPoolSize=10   (object type: HikariProxyConnection)
3) After close() on all 3  : active=0, idle=3, total=3, threadsWaiting=0, maxPoolSize=10
```

SQL injection demo:

```
[VULNERABLE] ... WHERE department_name = '' OR '1'='1'    Rows returned: 8
[SAFE]       ... WHERE department_name = ?                Rows returned: 0
```

Application log (`logs/employee-manager.log`), password never present:

```
INFO  Main - Configuration loaded: AppConfig[url=jdbc:postgresql://localhost:5432/employee_db, user=emp_app, password=****, ...]
INFO  DatabaseInitializer - Flyway finished: 5 migration(s) executed, schema version is now 5
INFO  TransactionManager - Transaction started: transferEmployee (isolation=READ_COMMITTED)
INFO  TransactionManager - Transaction committed: transferEmployee
WARN  TransactionManager - Transaction rolled back: deliberately failing transfer (reason: PSQLException)
```

## 32. SQL queries to verify data

```bash
docker compose exec postgres psql -U emp_app -d employee_db
```

```sql
SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;  -- migrations applied
SELECT count(*) FROM employee;
SELECT d.department_name, count(*) AS employees, round(avg(e.salary), 2) AS avg_salary
  FROM employee e JOIN department d USING (department_id)
 GROUP BY d.department_name ORDER BY d.department_name;
SELECT * FROM employee_history ORDER BY changed_at DESC LIMIT 10;              -- transfers
SELECT email, count(*) FROM employee GROUP BY email HAVING count(*) > 1;        -- must return 0 rows
SELECT conname, contype FROM pg_constraint WHERE conrelid = 'employee'::regclass;
SELECT pid, application_name, state FROM pg_stat_activity WHERE datname = 'employee_db';  -- pooled connections
```

## 33. Troubleshooting

| Symptom | Cause / fix |
|---------|-------------|
| `Configuration problem: DB_PASSWORD is not set` | Create `.env` from `.env.example`, or export `DB_PASSWORD`. In IntelliJ make sure the working directory is the project root. |
| `Could not start the application: Connection refused` | Database not running: `docker compose up -d` and wait for `healthy`. Check `DB_HOST`/`DB_PORT`. Details: `logs/employee-manager.log`. |
| `password authentication failed for user "emp_app"` | The password in `.env` differs from the one used when the volume was first created. Run `docker compose down -v`, then `docker compose up -d` (deletes data). |
| `port is already allocated` (5432) | Another PostgreSQL is running. Set `DB_PORT=5433` in `.env`, then `docker compose up -d` again. |
| `invalid target release: 25` / `release version 25 not supported` | Maven runs on an older JDK. Use JDK 25 (`java -version`, `mvn -v`, IntelliJ Project SDK, `JAVA_HOME`). |
| `Interpolation problem: required variable POSTGRES_SUPERUSER_PASSWORD is missing` | `.env` is missing; copy `.env.example`. |
| Integration tests are skipped | Reason is printed (usually no `DB_PASSWORD` or database down). Start the DB and rerun; use `TEST_REQUIRE_DB=true` to fail instead of skip. |
| `database "employee_db_test" does not exist` | The volume was created before the init script was available. `docker compose down -v` and start again. |
| Flyway checksum / "Detected failed migration" | A script was edited after being applied. In development: `docker compose down -v`. In production: add a new `V6__...` script. |
| `exec:java` shows no menu input | Run it from a real terminal (or IntelliJ's Run window) so standard input is attached. |
| Init script `^M` / "bad interpreter" on Windows | Line endings were converted. `.gitattributes` forces LF for `*.sh`; re-checkout or run `dos2unix docker/postgres/init/01-create-app-user.sh`. |
| Mockito warning about dynamic agent loading | Already handled by `-XX:+EnableDynamicAgentLoading` in the Surefire configuration. |

## 34. Design decisions

- **DAO methods receive a `Connection`** instead of owning one: this makes multi-DAO transactions explicit and trivial to verify.
- **`TransactionManager` + lambdas (`SqlWork`)** remove repeated commit/rollback code while keeping JDBC calls visible.
- **Unchecked application exceptions, checked `SQLException` in DAOs**: JDBC details stop at the service boundary.
- **Translate by SQLState, not by message text** (messages vary with server language and version).
- **Identity columns (`GENERATED ALWAYS AS IDENTITY`)** instead of legacy `SERIAL`.
- **`INSERT ... RETURNING`** to obtain generated keys in one round trip.
- **`SELECT ... FOR UPDATE`** in transfers so two concurrent transfers of the same employee cannot interleave.
- **Salary updates are relative SQL (`salary * ?`)** so they can never overwrite concurrent changes with stale values.
- **Unique e-mail stored lower-case** and normalised in the service so case differences cannot bypass the constraint.
- **Jar + `lib/` folder** instead of a shaded jar: no resource merging problems (Flyway's service loader files stay intact).
- **Console logging off by default**: an interactive menu should not be interleaved with log lines; the file log carries everything.
- **Manual dependency injection** in `ApplicationContext`: no framework needed at this size, and the wiring is readable in one screen.
- **Real PostgreSQL in tests**: H2 differs in the exact areas the project demonstrates.
- **ON DELETE CASCADE for history**: deleting an employee removes their audit rows. If audit retention matters, change this to `RESTRICT` or a soft delete.

## 35. Future enhancements

- Testcontainers so `mvn test` can start its own PostgreSQL without Docker Compose.
- Soft delete and a full audit log (who/when/what) for all changes, not only transfers.
- Pagination with keyset ("seek") queries for very large tables.
- Optimistic locking (a `version` column) for concurrent edits.
- `reWriteBatchedInserts=true` and PostgreSQL `COPY` for even faster imports.
- A REST or web front end on top of the same service layer.
- Metrics (Micrometer/Prometheus) from the Hikari pool and a structured JSON log format.
- Role-based access: read-only database role for reporting.
