# Employee_Database_Manager
# Employee Database Manager

A layered Java-based database management application demonstrating Core JDBC, PostgreSQL integration, transaction management, connection pooling, batch processing, database migration, and secure database access.

![Java 25](https://img.shields.io/badge/Java-25-ED8B00?logo=openjdk&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-3.9%2B-C71A36?logo=apachemaven&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-17-4169E1?logo=postgresql&logoColor=white)
![JDBC](https://img.shields.io/badge/JDBC-Core-007396)
![HikariCP](https://img.shields.io/badge/HikariCP-6.3.0-2E7D32)
![Flyway](https://img.shields.io/badge/Flyway-11.8.2-CC0200?logo=flyway&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)
![JUnit 5](https://img.shields.io/badge/JUnit-5-25A162?logo=junit5&logoColor=white)

---

## Table of Contents

- [Project Overview](#project-overview)
- [Key Features](#key-features)
- [Technology Stack](#technology-stack)
- [Architecture](#architecture)
- [Project Structure](#project-structure)
- [Database Design](#database-design)
- [Prerequisites](#prerequisites)
- [Running the Project Locally Using IntelliJ IDEA](#running-the-project-locally-using-intellij-idea)
- [Running the Project Using Docker](#running-the-project-using-docker)
- [Important Technical Implementations](#important-technical-implementations)
- [Application Workflow](#application-workflow)
- [Troubleshooting](#troubleshooting)
- [Future Enhancements](#future-enhancements)
- [Author and Repository Information](#author-and-repository-information)

---

## Project Overview

Employee Database Manager is an interactive, menu-driven console application for managing employees and departments stored in PostgreSQL.

**What it does.** It supports the usual create, read, update and delete operations on employees, department search, and department transfers that are recorded in an audit table. Beyond that, it contains runnable demonstrations (from the console menu) of transactions, savepoints, isolation levels with two live connections, JDBC batching, connection pool statistics, database metadata and SQL injection prevention.

**Why it was developed.** Most JDBC examples stop at a single `Statement` inside `main()`. Real backend code also needs pooled connections, atomic multi-step operations, safe handling of user input, efficient bulk operations, versioned schemas and useful error handling. This project puts those concerns together in one small code base.

**Problem it addresses.** Frameworks such as Hibernate and Spring Data hide what happens between Java and the database. When something goes wrong (a deadlock, a serialization failure, a leaked connection) that hidden layer is exactly what needs to be understood.

**Why Core JDBC instead of Hibernate or JPA.** The project is intentionally about database interaction at the JDBC level. Every SQL statement, parameter binding, commit and rollback is written explicitly, so it is visible where transactions begin and end, how resources are released and how PostgreSQL errors surface as `SQLException`. Spring Boot, Hibernate, JPA and Spring `JdbcTemplate` are deliberately not used.

**Backend engineering concepts demonstrated:** layered architecture, the DAO pattern, manual transaction management, transaction isolation, connection pooling, batch processing, schema migration, exception translation, least-privilege database access, environment-based configuration and automated testing against a real PostgreSQL database.

---

## Key Features

Everything listed here exists in the source code. Menu numbers refer to the console menu.

| Area | Implemented feature | Menu |
|------|--------------------|------|
| CRUD | Add, view (sorted and paged), find by ID, update, delete employees | 1 to 5 |
| Departments | List departments; search employees by department (sorted and paged); 8 departments loaded by Flyway | 6 |
| Transfers | Transfer one employee, or move every employee of a department to another, with history rows; view history | 7 |
| Transactions | Manual commit/rollback through a central `TransactionManager`; atomic transfer (update + history insert on one connection); savepoint demo | 7, 11 |
| Isolation | Demos for READ COMMITTED, REPEATABLE READ and SERIALIZABLE using two connections; retry on serialization failure | 12 |
| Batch processing | Bulk insert of generated employees (default 10,000) and bulk salary update; configurable batch size; per-chunk or all-or-nothing commit | 8, 9 |
| Connection pooling | HikariCP pool with live statistics and a borrow/return demo | 13 |
| SQL safety | `PreparedStatement` for all values, allow-listed sort columns, input validation, SQL injection demo | 14 |
| JDBC API | `DriverManager` versus `DataSource`; `executeQuery`, `executeUpdate`, `execute` | 15 |
| Metadata | `DatabaseMetaData` and `ResultSetMetaData` demonstrations | 10 |
| Architecture | DAO pattern with interfaces and JDBC implementations; service layer; custom exceptions; `DatabaseExceptionTranslator` | |
| Database | PostgreSQL schema managed by Flyway (5 migrations, run automatically at startup) | |
| Operations | Docker Compose (PostgreSQL, optional application container), environment-based credentials, SLF4J/Logback file logging | |
| Testing | JUnit 5 unit tests, Mockito-based tests, and integration tests that run against real PostgreSQL | |

---

## Technology Stack

Versions are taken from `pom.xml` and `docker-compose.yml`.

| Technology | Version | Purpose |
|-----------|---------|---------|
| Java | 25 | Application development |
| Maven | 3.9+ | Dependency and build management |
| PostgreSQL | 17 (`postgres:17-alpine` in Docker) | Relational database |
| PostgreSQL JDBC Driver | 42.7.7 | JDBC connectivity |
| HikariCP | 6.3.0 | Connection pooling |
| Flyway (`flyway-core`, `flyway-database-postgresql`) | 11.8.2 | Database migration |
| SLF4J / Logback | 2.0.17 / 1.5.18 | Logging |
| JUnit Jupiter (JUnit 5) | 5.12.2 | Testing |
| Mockito (`mockito-core`) | 5.20.0 | Mock-based testing |
| Docker and Docker Compose | recent versions | Containerization and orchestration |

---

## Architecture

The application is a classic layered design. Each layer only talks to the layer below it.

```mermaid
flowchart TB
    User([User at the console]) --> UI

    subgraph APP["Java application"]
        UI["Presentation layer<br/>ConsoleMenu, ConsoleInput"]
        SVC["Service layer<br/>EmployeeService, DepartmentService, BatchProcessor"]
        TM["TransactionManager<br/>begin, commit, rollback, retry"]
        DAO["DAO layer<br/>EmployeeDao, DepartmentDao, EmployeeHistoryDao"]
        EXC["Exception layer<br/>DatabaseExceptionTranslator"]
        CFG["Configuration layer<br/>AppConfig, DataSourceFactory, DatabaseInitializer"]
    end

    UI --> SVC
    SVC --> TM
    SVC --> DAO
    TM --> EXC
    DAO -->|"JDBC (PreparedStatement)"| POOL["HikariCP connection pool"]
    TM -->|"borrow and return connection"| POOL
    POOL --> DB[("PostgreSQL")]
    CFG -->|"creates the pool"| POOL
    CFG -->|"Flyway migrate at startup"| DB
```

### Layer responsibilities

| Layer | Package(s) | Responsibility |
|-------|-----------|----------------|
| Presentation | `presentation` | Reads input, calls services, prints results and readable error messages. Contains no SQL and no business rules. |
| Service | `service`, `service.impl` | Validation, business rules, **transaction boundaries**, coordinating several DAOs. `BatchProcessor` implements chunked batch processing. |
| JDBC infrastructure | `jdbc` | `TransactionManager` borrows connections, starts/commits/rolls back transactions, restores connection settings and retries conflicting transactions. |
| DAO | `dao`, `dao.impl` | SQL and JDBC only. Every method receives the `Connection` to use, so the service decides which transaction a call belongs to. |
| Model | `model` | Immutable records (`Employee`, `Department`, `EmployeeHistory`, `BatchResult`) and enums (`CommitMode`, `EmployeeSortColumn`, `SortDirection`). |
| Configuration | `config` | Reads environment settings (`AppConfig`), builds the HikariCP pool (`DataSourceFactory`), runs Flyway (`DatabaseInitializer`), reports pool statistics (`PoolInfo`). |
| Exception | `exception` | Custom unchecked exceptions and `DatabaseExceptionTranslator`, which maps PostgreSQL SQLState codes to them. |
| Utility | `util` | `EmployeeValidator`, `DotEnvLoader`, `SampleDataGenerator`, `TablePrinter`. |
| Metadata | `metadata` | `DatabaseMetadataService` (`DatabaseMetaData` and `ResultSetMetaData`). |
| Demo | `demo` | Runnable explanations of pooling, transactions, isolation and SQL injection. |
| Database | PostgreSQL | Tables, constraints and indexes created by Flyway scripts. |

Flyway runs once at startup, before the menu is shown, through the same connection pool the application uses.

---

## Project Structure

```text
employee-database-manager/
├── pom.xml
├── Dockerfile
├── docker-compose.yml
├── .env.example                          # template for local settings (placeholders only)
├── .gitignore
├── .gitattributes                        # keeps LF line endings for *.sh
├── .dockerignore
├── LICENSE
├── README.md
├── docker/
│   └── postgres/
│       └── init/
│           └── 01-create-app-user.sh     # creates the application DB user and databases (Docker only)
└── src/
    ├── main/
    │   ├── java/com/example/employeemanager/
    │   │   ├── Main.java                 # entry point
    │   │   ├── ApplicationContext.java   # wires all components (manual constructor injection)
    │   │   ├── config/                   # AppConfig, DataSourceFactory, DatabaseInitializer, PoolInfo
    │   │   ├── model/                    # Employee, Department, EmployeeHistory, BatchResult,
    │   │   │                             # CommitMode, EmployeeSortColumn, SortDirection
    │   │   ├── dao/                      # EmployeeDao, DepartmentDao, EmployeeHistoryDao
    │   │   │   └── impl/                 # JdbcEmployeeDao, JdbcDepartmentDao, JdbcEmployeeHistoryDao
    │   │   ├── jdbc/                     # TransactionManager, SqlWork, IsolationLevels
    │   │   ├── service/                  # EmployeeService, DepartmentService, BatchProcessor
    │   │   │   └── impl/                 # EmployeeServiceImpl, DepartmentServiceImpl
    │   │   ├── exception/                # EmployeeManagerException, EmployeeNotFoundException,
    │   │   │                             # DuplicateEmployeeException, InvalidEmployeeDataException,
    │   │   │                             # DatabaseOperationException, TransactionException,
    │   │   │                             # ConfigurationException, DatabaseExceptionTranslator
    │   │   ├── util/                     # EmployeeValidator, DotEnvLoader, SampleDataGenerator, TablePrinter
    │   │   ├── metadata/                 # DatabaseMetadataService
    │   │   ├── demo/                     # TransactionIsolationDemo, TransactionManagementDemo,
    │   │   │                             # ConnectionPoolDemo, SqlInjectionDemo, JdbcApiDemo,
    │   │   │                             # DemoSuite, DemoData
    │   │   └── presentation/             # ConsoleMenu, ConsoleInput
    │   └── resources/
    │       ├── db/migration/             # V1 .. V5 Flyway scripts
    │       └── logback.xml
    └── test/java/com/example/employeemanager/
        ├── support/                      # IntegrationTestBase, TestServices
        ├── config/                       # AppConfigTest
        ├── dao/                          # EmployeeCrudIntegrationTest, MigrationIntegrationTest
        ├── demo/                         # DemoIntegrationTest
        ├── exception/                    # DatabaseExceptionTranslatorTest
        ├── jdbc/                         # TransactionManagerTest
        ├── model/                        # EmployeeSortColumnTest
        ├── service/                      # EmployeeServiceImplTest, BatchProcessorTest,
        │                                 # BatchProcessingIntegrationTest, TransferTransactionIntegrationTest
        └── util/                         # EmployeeValidatorTest, DotEnvLoaderTest, SampleDataGeneratorTest
```

Generated folders (`target/`, `logs/`) and the local `.env` file are created at runtime and are excluded by `.gitignore`.

---

## Database Design

The schema is created by the Flyway scripts in `src/main/resources/db/migration/`.

| Script | Content |
|--------|---------|
| `V1__create_department_table.sql` | `department` table |
| `V2__create_employee_table.sql` | `employee` table with constraints |
| `V3__create_employee_history_table.sql` | `employee_history` table |
| `V4__add_employee_indexes.sql` | Indexes |
| `V5__insert_initial_departments.sql` | Eight reference departments |

### Entity Relationship Diagram

```mermaid
erDiagram
    DEPARTMENT ||--o{ EMPLOYEE : "employs"
    EMPLOYEE ||--o{ EMPLOYEE_HISTORY : "has transfers"
    DEPARTMENT ||--o{ EMPLOYEE_HISTORY : "old and new department"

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
        numeric salary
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

### Tables

**`department`**

| Column | Type | Constraint |
|--------|------|-----------|
| `department_id` | `INTEGER GENERATED ALWAYS AS IDENTITY` | Primary key `pk_department` |
| `department_name` | `VARCHAR(100) NOT NULL` | Unique `uq_department_name` |
| `location` | `VARCHAR(100)` | |
| `created_at` | `TIMESTAMPTZ NOT NULL` | Default `CURRENT_TIMESTAMP` |

**`employee`**

| Column | Type | Constraint |
|--------|------|-----------|
| `employee_id` | `BIGINT GENERATED ALWAYS AS IDENTITY` | Primary key `pk_employee` |
| `first_name`, `last_name` | `VARCHAR(100) NOT NULL` | |
| `email` | `VARCHAR(255) NOT NULL` | Unique `uq_employee_email` (the application stores it in lower case) |
| `salary` | `NUMERIC(12,2) NOT NULL DEFAULT 0` | Check `ck_employee_salary_non_negative` (`salary >= 0`) |
| `department_id` | `INTEGER NOT NULL` | Foreign key `fk_employee_department` to `department`, `ON UPDATE CASCADE ON DELETE RESTRICT` |
| `joining_date` | `DATE NOT NULL` | Default `CURRENT_DATE` |
| `created_at`, `updated_at` | `TIMESTAMPTZ NOT NULL` | Default `CURRENT_TIMESTAMP` |

**`employee_history`** (audit trail of department transfers)

| Column | Type | Constraint |
|--------|------|-----------|
| `history_id` | `BIGINT GENERATED ALWAYS AS IDENTITY` | Primary key `pk_employee_history` |
| `employee_id` | `BIGINT NOT NULL` | Foreign key `fk_history_employee`, `ON DELETE CASCADE` |
| `old_department_id` | `INTEGER` | Foreign key `fk_history_old_department`, `ON DELETE RESTRICT` |
| `new_department_id` | `INTEGER NOT NULL` | Foreign key `fk_history_new_department`, `ON DELETE RESTRICT` |
| `changed_at` | `TIMESTAMPTZ NOT NULL` | Default `CURRENT_TIMESTAMP` |
| `remarks` | `VARCHAR(500)` | |
| (table check) | | `ck_history_department_changed`: old and new department must differ |

Deleting an employee also deletes that employee's history rows (`ON DELETE CASCADE`).

### Indexes (`V4__add_employee_indexes.sql`)

PostgreSQL creates indexes for primary keys and unique constraints automatically. Foreign key columns are not indexed automatically, so these are added explicitly:

| Index | Table and column |
|-------|------------------|
| `idx_employee_department_id` | `employee (department_id)` |
| `idx_employee_last_name` | `employee (last_name)` |
| `idx_employee_salary` | `employee (salary)` |
| `idx_employee_joining_date` | `employee (joining_date)` |
| `idx_history_employee_id` | `employee_history (employee_id)` |
| `idx_history_changed_at` | `employee_history (changed_at DESC)` |

---

## Prerequisites

| Software | Needed for |
|----------|-----------|
| Java JDK 25 | Building and running (`<maven.compiler.release>` is 25) |
| Apache Maven 3.9+ | Build and tests (IntelliJ's bundled Maven also works) |
| IntelliJ IDEA | Recommended IDE for the local workflow |
| PostgreSQL 17 | Local database (not needed if you use the Docker database only) |
| Git | Cloning the repository |
| Docker Desktop | Only for the Docker workflow |

Verify the installations:

```bash
java -version
mvn -version
```

Both must report Java 25. `mvn -version` prints the JDK Maven is using; if it shows an older version, set `JAVA_HOME` to the JDK 25 directory.

---

## Running the Project Locally Using IntelliJ IDEA

### Step 1: Clone the repository

```bash
git clone YOUR_GITHUB_REPOSITORY_URL
```

```bash
cd employee-database-manager
```

### Step 2: Open the project in IntelliJ IDEA

1. Start IntelliJ IDEA.
2. Choose **Open** and select the cloned project directory (the one that contains `pom.xml`).
3. Trust the project and wait while Maven imports the dependencies (progress is shown at the bottom right).
4. Open **File > Project Structure > Project** and set **SDK** to JDK 25 and **Language level** to 25. If JDK 25 is not listed, use **Add SDK > Download JDK**.
5. Verify the Maven JDK: **Settings > Build, Execution, Deployment > Build Tools > Maven > Importing > JDK for importer** should be JDK 25 (or "Use Project JDK").

### Step 3: Install and configure PostgreSQL

Install PostgreSQL 17 from [postgresql.org/download](https://www.postgresql.org/download/) (the installer includes pgAdmin). Remember the password you set for the `postgres` superuser.

**The application should not connect as the `postgres` superuser.** A superuser bypasses all permission checks, so a bug or an injection flaw would have unlimited power. The application connects as a dedicated role, `emp_app`, that owns only its own databases. Flyway runs the schema scripts as that role.

When PostgreSQL is installed locally, the Docker initialization script is not used, so create the role and databases yourself. In pgAdmin open **Tools > Query Tool** on the `postgres` database (or use `psql -U postgres`) and run the statements **one at a time**, because `CREATE DATABASE` cannot run inside a combined transaction:

```sql
CREATE ROLE emp_app LOGIN PASSWORD 'your_password';
```

```sql
CREATE DATABASE employee_db OWNER emp_app;
```

```sql
CREATE DATABASE employee_db_test OWNER emp_app;
```

`employee_db` is the application database. `employee_db_test` is used by the integration tests, which **delete all rows of the `employee` and `employee_history` tables** at the start of every test, so never point `TEST_DB_NAME` at a database that holds data you care about.

The tables are not created by hand. Flyway creates them automatically when the application first starts.

### Step 4: Configure environment variables

Copy the template:

```bash
cp .env.example .env
```

Windows PowerShell:

```powershell
Copy-Item .env.example .env
```

Edit `.env` and set the password of the `emp_app` role you just created:

```properties
DB_HOST=localhost
DB_PORT=5432
DB_NAME=employee_db
DB_USER=emp_app
DB_PASSWORD=your_password
TEST_DB_NAME=employee_db_test
```

| Variable | Default | Meaning |
|----------|---------|---------|
| `DB_HOST` | `localhost` | Database host |
| `DB_PORT` | `5432` | Database port |
| `DB_NAME` | `employee_db` | Application database |
| `DB_USER` | `emp_app` | Application database user |
| `DB_PASSWORD` | none, **required** | Password of `DB_USER`; the application refuses to start without it |
| `TEST_DB_NAME` | `employee_db_test` | Database used by integration tests |
| `BATCH_SIZE` | `500` | Default JDBC batch (chunk) size |
| `DB_POOL_MAX_SIZE` | `10` | HikariCP maximum pool size |
| `DB_POOL_MIN_IDLE` | `2` | HikariCP minimum idle connections |
| `DB_POOL_CONNECTION_TIMEOUT_MS` | `10000` | Wait time for a free connection |
| `DB_POOL_IDLE_TIMEOUT_MS` | `600000` | Idle time before surplus connections are retired |
| `CONSOLE_LOG_LEVEL` | `OFF` | Log level printed to the console (the log file is always written) |
| `APP_LOG_LEVEL` | `INFO` | Log level of the application's own loggers |

The variables `POSTGRES_SUPERUSER` and `POSTGRES_SUPERUSER_PASSWORD` in `.env.example` are used **only by Docker Compose**. They are ignored when you run against a local PostgreSQL.

> **`.env` contains local credentials. It is listed in `.gitignore` and must never be committed.** Only `.env.example`, which contains placeholders, belongs in the repository.

**Does the application load `.env` automatically?** Yes. `AppConfig.fromEnvironment()` reads real environment variables and also reads a `.env` file from the **current working directory** (via `util/DotEnvLoader`). Real environment variables take precedence over values in `.env`. IntelliJ itself does **not** read `.env` files, so what matters is that the run configuration's **working directory is the project root**, the folder that contains `.env`. Alternatively, set the variables directly in the Run Configuration (next step).

### Step 5: Configure the IntelliJ Run Configuration

1. Open `src/main/java/com/example/employeemanager/Main.java` and click the green arrow beside `main`, then choose **Run 'Main.main()'** once. This creates a run configuration named `Main`.
2. Open **Run > Edit Configurations** and select **Main**.
3. Confirm the **Main class** is `com.example.employeemanager.Main` and the **JDK** is 25.
4. Set **Working directory** to the project root. This is required for `.env` to be found.
5. Optional: instead of using `.env`, click **Modify options > Environment variables** and enter the settings as a semicolon-separated list:

   ```text
   DB_HOST=localhost;DB_PORT=5432;DB_NAME=employee_db;DB_USER=emp_app;DB_PASSWORD=your_password
   ```

6. Click **Apply**, then **OK**.

The application is interactive: click inside the **Run** window to type menu choices.

### Step 6: Build the project

```bash
mvn clean install
```

What Maven does:

1. `clean` deletes the old `target/` folder.
2. Copies resources (Flyway scripts, `logback.xml`) and compiles the sources with `--release 25`.
3. Compiles and runs the tests with Surefire. Integration tests use the database from `TEST_DB_NAME`; if no database is reachable they are skipped with a printed reason.
4. Packages `target/employee-database-manager.jar` and copies runtime dependencies to `target/lib/`.
5. `install` copies the artifact into your local Maven repository (`~/.m2`).

To skip the tests: `mvn clean install -DskipTests`.

### Step 7: Run the application

Either run `Main` from IntelliJ (the green arrow), or from a terminal in the project root:

```bash
mvn exec:java
```

Alternatively, after `mvn package`, run the jar (keep `target/lib` next to it, because the jar's manifest references `lib/`):

```bash
java -jar target/employee-database-manager.jar
```

Run these from the project root so `.env` is found. On success the banner `EMPLOYEE DATABASE MANAGER` and the main menu (options 1 to 15 and 0) appear.

### Step 8: Verify database migrations

On startup `DatabaseInitializer` runs Flyway, which applies any new scripts from `db/migration` and records them in `flyway_schema_history`. Verify in pgAdmin or `psql -U emp_app -d employee_db`:

```sql
SELECT installed_rank, version, description, success
FROM flyway_schema_history
ORDER BY installed_rank;
```

Expected: five rows (versions 1 to 5) with `success = true`.

```sql
SELECT table_name
FROM information_schema.tables
WHERE table_schema = 'public'
ORDER BY table_name;
```

Expected tables: `department`, `employee`, `employee_history`, `flyway_schema_history`.

```sql
SELECT department_id, department_name, location FROM department ORDER BY department_id;
```

Expected: the eight departments from `V5`.

### Step 9: Run the tests

Run all tests:

```bash
mvn clean test
```

Run one test class:

```bash
mvn -Dtest=EmployeeValidatorTest test
```

In IntelliJ: right-click `src/test/java` and choose **Run 'All Tests'**.

| Kind | Classes | Needs PostgreSQL |
|------|---------|------------------|
| Unit tests (JUnit 5, Mockito) | `EmployeeServiceImplTest`, `TransactionManagerTest`, `BatchProcessorTest`, `EmployeeValidatorTest`, `DatabaseExceptionTranslatorTest`, `AppConfigTest`, `DotEnvLoaderTest`, `EmployeeSortColumnTest`, `SampleDataGeneratorTest` | No (JDBC objects are mocked) |
| Integration tests | `EmployeeCrudIntegrationTest`, `TransferTransactionIntegrationTest`, `BatchProcessingIntegrationTest`, `MigrationIntegrationTest`, `DemoIntegrationTest` | Yes, a real PostgreSQL |

Integration tests connect with the same `DB_HOST`, `DB_PORT`, `DB_USER` and `DB_PASSWORD` as the application, but to the database named by `TEST_DB_NAME`. They run the Flyway migrations on it, then empty `employee_history` and `employee` before each test. H2 is deliberately not used, because transaction isolation, SQLState codes and constraint behaviour differ from PostgreSQL. If the database cannot be reached, integration tests are skipped and the reason is printed; set the environment variable `TEST_REQUIRE_DB=true` to make that a failure instead.

<!-- Author note: this README does not state test results. Run `mvn clean test` against your own PostgreSQL and add a result line if you want one. -->

---

## Running the Project Using Docker

Docker is an alternative to installing PostgreSQL on your machine. Compose defines two services:

| Service | Purpose | Started by |
|---------|---------|-----------|
| `postgres` | PostgreSQL 17 with a persistent volume, health check and an init script | `docker compose up -d` |
| `app` | The Java application, built from the `Dockerfile` | Only with the `app` profile |

```mermaid
flowchart LR
    Dev(["Developer terminal<br/>docker compose --profile app run --rm app"]) --> APP

    subgraph NET["Docker Compose network"]
        APP["app container<br/>Java application<br/>DB_HOST=postgres, DB_PORT=5432"]
        PG[("postgres container<br/>PostgreSQL 17, internal port 5432")]
        VOL[("Named volume<br/>employee_pgdata")]
        APP -->|"JDBC over the service name postgres"| PG
        PG --- VOL
    end

    HostTools["Host tools: pgAdmin, psql, a locally run Java app"] -->|"localhost:DB_PORT (published port)"| PG
```

<!-- Author note: the Docker configuration below follows the files in this repository. Run through it once on your machine before publishing and adjust anything that behaves differently. -->

### Step 1: Install Docker Desktop

1. Download Docker Desktop for Windows from [docker.com](https://www.docker.com/products/docker-desktop/) and install it (the WSL 2 backend is the default).
2. Start Docker Desktop and wait until it reports that the engine is running.
3. Verify:

```bash
docker --version
```

```bash
docker compose version
```

### Step 2: Configure environment variables

```bash
cp .env.example .env
```

Windows PowerShell:

```powershell
Copy-Item .env.example .env
```

Edit `.env` and replace the placeholders:

```properties
POSTGRES_SUPERUSER=postgres
POSTGRES_SUPERUSER_PASSWORD=choose-an-admin-password
DB_NAME=employee_db
DB_USER=emp_app
DB_PASSWORD=choose-an-application-password
TEST_DB_NAME=employee_db_test
DB_HOST=localhost
DB_PORT=5432
```

There are two separate sets of credentials:

- **PostgreSQL administrator** (`POSTGRES_SUPERUSER`, `POSTGRES_SUPERUSER_PASSWORD`): the container's superuser, used for administration only.
- **Application user** (`DB_USER`, `DB_PASSWORD`): created by `docker/postgres/init/01-create-app-user.sh` as a non-superuser that owns `employee_db` and `employee_db_test`. The application connects with this user.

Compose refuses to start if `POSTGRES_SUPERUSER_PASSWORD` or `DB_PASSWORD` is missing. Never commit `.env`.

### Step 3: Understand port mapping

The Compose file publishes the container port with `"${DB_PORT:-5432}:5432"` (host port : container port).

| Who connects | Host name | Port |
|--------------|-----------|------|
| The Java app **inside** Docker | `postgres` (the Compose service name) | `5432` (internal; fixed in `docker-compose.yml`) |
| pgAdmin, `psql` or the Java app run from IntelliJ | `localhost` | the value of `DB_PORT` in `.env` |

- If a local PostgreSQL already uses port 5432, set `DB_PORT=5433` in `.env`. Docker then publishes PostgreSQL on host port 5433, while inside the Docker network it still listens on 5432.
- `DB_PORT` is a single setting that is used both to publish the Docker port and by the application when you run it from IntelliJ. With `DB_PORT=5433` and `DB_HOST=localhost`, a locally started application talks to the Docker database. To use a local PostgreSQL on 5432 again, change `DB_PORT` back to `5432`.
- The application container must use the hostname `postgres`, never `localhost`: inside a container, `localhost` refers to the container itself. Compose sets `DB_HOST=postgres` and `DB_PORT=5432` for the `app` service automatically.

### Step 4: Start PostgreSQL

```bash
docker compose up -d postgres
```

This pulls `postgres:17-alpine` (first run only), creates the `employee_pgdata` volume, starts the `employee-postgres` container in the background and, on first start, runs the init script that creates the application user and the two databases. A plain `docker compose up -d` does the same, because the `app` service has the `app` profile and is not started by default.

### Step 5: Verify container health

```bash
docker compose ps
```

The `postgres` service should show `healthy` after a few seconds (the health check runs `pg_isready`). If it stays `starting` or becomes `unhealthy`:

```bash
docker compose logs postgres
```

Look for `database system is ready to accept connections` and for the line printed by the init script: `Created application role 'emp_app' and databases ...`.

### Step 6: Run the Java application inside Docker

```bash
docker compose --profile app run --rm app
```

- **The `app` profile** marks the `app` service as optional. It only starts when requested with `--profile app`, which is why `docker compose up -d` starts PostgreSQL alone.
- `run --rm` builds the image if necessary (multi-stage `Dockerfile`: Maven with JDK 25 builds the jar, JRE 25 runs it as a non-root user), waits until `postgres` is healthy (`depends_on: condition: service_healthy`), starts an interactive container and removes it when you exit.
- The application connects to the database using `DB_HOST=postgres` and `DB_PORT=5432`, the service name and internal port inside the Compose network.
- **`stdin_open: true` and `tty: true`** are required because this is an interactive console program: they keep standard input open and attach a terminal so you can type menu choices.
- Credentials are passed to the container as environment variables at run time; they are not baked into the image.

The Docker build skips the tests (`mvn -DskipTests package`) because they need a live database; run them from your machine with `mvn clean test`.

### Step 7: Stop containers

```bash
docker compose down
```

This stops and removes the containers and network. The data stays in the `employee_pgdata` volume, so the next `docker compose up -d postgres` finds your data again.

> **Warning:** `docker compose down -v` also deletes the Compose-managed volume and **permanently erases all database data**. Use it only when you want a completely fresh database.

### Step 8: How the initialization script behaves

The official PostgreSQL image runs the scripts in `/docker-entrypoint-initdb.d` (here `docker/postgres/init/01-create-app-user.sh`) **only when the data directory is empty**, that is, the first time a new volume is initialized.

Consequences:

- Changing `DB_USER`, `DB_PASSWORD`, `DB_NAME` or `TEST_DB_NAME` in `.env` later does **not** create new users or change the existing password inside an existing volume.
- If the credentials in `.env` no longer match what was stored in the volume, authentication fails. Either change the password inside PostgreSQL (`ALTER ROLE emp_app PASSWORD '...'`) or recreate the volume with `docker compose down -v` (this deletes the data) and start again.

---

## Important Technical Implementations

### 1. JDBC connection lifecycle

A connection is borrowed, used and returned in a fixed pattern:

1. Borrow a connection from the pool: `dataSource.getConnection()`.
2. For writes, call `setAutoCommit(false)`, run the work, then `commit()` or `rollback()`.
3. Restore the original auto-commit and isolation settings.
4. Close the connection. On a pooled connection `close()` returns it to the pool; it does not disconnect.

This lives in one place, `jdbc/TransactionManager`, so services do not repeat it. `TransactionManager.read(...)` runs auto-commit reads, `withConnection(...)` hands over a connection for custom commit control (used by batch processing) and `inTransaction(...)` runs a full transaction. Connections, statements and result sets are always opened with try-with-resources.

### 2. HikariCP connection pooling

Opening a PostgreSQL connection involves a network handshake and authentication, so a pool keeps connections open and lends them out. `config/DataSourceFactory` configures:

| Setting | Default | Property |
|---------|---------|----------|
| Maximum pool size | 10 | `DB_POOL_MAX_SIZE` |
| Minimum idle connections | 2 | `DB_POOL_MIN_IDLE` |
| Connection timeout | 10000 ms | `DB_POOL_CONNECTION_TIMEOUT_MS` |
| Idle timeout | 600000 ms | `DB_POOL_IDLE_TIMEOUT_MS` |

The pool is named `EmployeeManagerPool`, sets `ApplicationName` to `employee-database-manager` (visible in `pg_stat_activity`), and is closed by `ApplicationContext.close()` when the application exits. `config/PoolInfo` reads live statistics (active, idle, total, waiting threads), and menu option 13 (`demo/ConnectionPoolDemo`) shows them changing as connections are borrowed and returned. Menu option 15 (`demo/JdbcApiDemo`) compares `DriverManager.getConnection()` with the pooled `DataSource`.

### 3. DAO pattern

The DAO interfaces (`EmployeeDao`, `DepartmentDao`, `EmployeeHistoryDao`) define data access; `JdbcEmployeeDao`, `JdbcDepartmentDao` and `JdbcEmployeeHistoryDao` implement it with plain JDBC. A distinctive choice: every DAO method receives the `Connection`.

```java
Employee insert(Connection connection, Employee employee) throws SQLException;
int updateDepartment(Connection connection, long employeeId, int newDepartmentId) throws SQLException;
```

The service layer therefore controls which transaction a DAO call joins, and calling two different DAOs with the same connection puts both statements in one transaction. DAOs contain no commit or rollback logic and throw the checked `SQLException`; translation happens in the service layer.

### 4. PreparedStatement and SQL injection prevention

- **Every user-supplied value is bound** with `PreparedStatement` placeholders (for example `ps.setString(1, ...)` in `JdbcEmployeeDao`). SQL text and values are sent separately, so input cannot change the query's structure.
- **Dynamic sorting is allow-listed.** Column names cannot be bound as parameters, so `model/EmployeeSortColumn` and `model/SortDirection` are enums. User input is matched against the enum constants; only the constant's fixed SQL fragment (for example `e.salary`) is appended to `ORDER BY`. Anything else raises `InvalidEmployeeDataException`.
- **Table names in the metadata demo** are checked against the tables that actually exist in the database (`DatabaseMetadataService`) before they are used.
- **Input validation** (`util/EmployeeValidator`) checks lengths, e-mail format, non-negative salary and dates for friendly error messages; it is not the injection defence.
- **Least-privilege database user:** the application connects as `emp_app`, not as a superuser.

Menu option 14 (`demo/SqlInjectionDemo`) runs the input `' OR '1'='1` against a string-concatenated query (returns every department) and against a `PreparedStatement` (returns none). The destructive example is printed but never executed.

### 5. Transaction management

`TransactionManager.inTransaction(...)` runs `setAutoCommit(false)`, optionally `setTransactionIsolation(...)`, the work, then `commit()`, or `rollback()` on any exception, and finally restores the connection's settings.

The department transfer in `EmployeeServiceImpl.transferEmployee(...)`:

```mermaid
flowchart TD
    S(["transferEmployee"]) --> B["Borrow connection, setAutoCommit(false)"]
    B --> L["SELECT department_id ... FOR UPDATE<br/>locks the employee row"]
    L -->|not found| NF["EmployeeNotFoundException"] --> RB
    L --> U["UPDATE employee SET department_id"]
    U -->|"error, for example foreign key violation"| RB
    U --> H["INSERT INTO employee_history"]
    H -->|error| RB["rollback: both writes undone"]
    H --> C["commit: both writes saved"]
    RB --> R(["exception to the caller"])
    C --> OK(["updated Employee returned"])
```

Both DAO calls receive the same `Connection`, so they commit or roll back together. `demo/TransactionManagementDemo` (menu 11) demonstrates `commit()`/`rollback()`, a successful transfer, a transfer whose second step fails (proving the first step is undone) and **savepoints**: `setSavepoint()` followed by `rollback(savepoint)` recovers from a failed statement without discarding earlier work in the same transaction.

### 6. ACID properties

| Property | How the project shows it |
|----------|--------------------------|
| Atomicity | The transfer's update and history insert commit or roll back together; `ALL_OR_NOTHING` batch mode rolls back everything on failure |
| Consistency | Constraints in the schema (primary keys, foreign keys, unique e-mail, `salary >= 0`, history check) are enforced by PostgreSQL, and violations are translated to application exceptions |
| Isolation | Configurable isolation levels, demonstrated with two connections (menu 12) |
| Durability | Provided by PostgreSQL once `commit()` returns; the application relies on the database for this |

### 7. Transaction isolation levels

`demo/TransactionIsolationDemo` (menu 12) opens two connections, A and B, and interleaves their steps from one thread so the output is deterministic. It uses `setTransactionIsolation()` and `getTransactionIsolation()` and demonstrates:

1. **READ COMMITTED:** A reads a salary, B changes it and commits, A reads again and sees the new value (a non-repeatable read).
2. **REPEATABLE READ:** A keeps seeing its original snapshot. When A tries to update the row B changed, PostgreSQL raises SQLState `40001`; the transaction is rolled back and re-run.
3. **Write skew:** two transactions each check a business rule and lower their own row. Under REPEATABLE READ both commit and the rule is violated; under SERIALIZABLE one fails with `40001` and the retry re-checks the rule and refuses.

### 8. PostgreSQL-specific isolation behavior

| PostgreSQL level | Behavior |
|------------------|----------|
| READ UNCOMMITTED | Accepted by the driver but behaves exactly like READ COMMITTED; dirty reads never happen |
| READ COMMITTED (default) | Each statement sees data committed before that statement started |
| REPEATABLE READ | One snapshot per transaction; updating a row changed since the snapshot fails with `40001` |
| SERIALIZABLE | Adds detection of dangerous read/write patterns; may fail with `40001` |

Two PostgreSQL behaviors matter in this project:

- **Aborted transactions.** After any failed statement, PostgreSQL rejects all further commands in that transaction until it is rolled back. `BatchProcessor` therefore always calls `rollback()` after a failed chunk, and the savepoint demo shows how to recover mid-transaction.
- **Serialization failures and deadlocks** (`40001`, `40P01`) are expected at the higher levels, not bugs. `DatabaseExceptionTranslator` turns them into a `TransactionException` with `isRetryable() == true`, and `TransactionManager.inTransactionWithRetry(...)` re-runs the whole transaction (with a small back-off, up to a maximum number of attempts). Retrying is only safe when the work has no side effects outside the database.

### 9. JDBC batch processing

`JdbcEmployeeDao.batchInsert(...)` and `batchMultiplySalary(...)` use `addBatch()` and `executeBatch()` for one chunk. `service/BatchProcessor` cuts the input into chunks of a configurable size (`BATCH_SIZE`, or typed in the menu) and controls commits according to `model/CommitMode`:

```mermaid
flowchart TD
    A["Items + batch size + CommitMode"] --> B["Borrow connection, setAutoCommit(false)"]
    B --> C{"More items?"}
    C -->|yes| D["Take next chunk"]
    D --> E["addBatch per item, executeBatch once"]
    E -->|success| F{"CommitMode"}
    F -->|PER_CHUNK| G["commit this chunk"] --> C
    F -->|ALL_OR_NOTHING| C
    E -->|"BatchUpdateException"| H["rollback"]
    H --> I{"CommitMode"}
    I -->|PER_CHUNK| J["record failed chunk, continue"] --> C
    I -->|ALL_OR_NOTHING| K["throw translated exception, nothing committed"]
    C -->|no| L{"CommitMode"}
    L -->|ALL_OR_NOTHING| M["single commit"]
    L -->|PER_CHUNK| N["finished"]
    M --> O["BatchResult"]
    N --> O
```

| | `PER_CHUNK` | `ALL_OR_NOTHING` |
|---|-------------|------------------|
| Commit | After every chunk | Once, at the end |
| On failure | Only the failing chunk is lost; earlier chunks stay committed | Everything is rolled back |
| Trade-off | Short transactions, but the result can be partial | Atomic, but one long transaction |

The result is reported in a `model/BatchResult`: items submitted, succeeded and failed, rows affected, chunks committed and failed, elapsed time and one error message per failed chunk. The bulk salary update multiplies in SQL (`salary = ROUND(salary * ?, 2)`), so it cannot overwrite a concurrent change with a stale value. Menu option 8 can inject a duplicate e-mail so the two modes can be compared.

### 10. BatchUpdateException handling

When a statement inside a batch fails, the driver throws `BatchUpdateException`. `JdbcEmployeeDao` catches it, calls `clearBatch()` and rethrows. `BatchProcessor` catches the failure (a `BatchUpdateException` is an `SQLException`), reads `getUpdateCounts()` for logging, and calls `rollback()`. In `PER_CHUNK` mode it records the failed chunk and continues; in `ALL_OR_NOTHING` mode it throws the exception translated by `DatabaseExceptionTranslator` (a duplicate e-mail becomes `DuplicateEmployeeException`). `BatchProcessor` also treats `Statement.SUCCESS_NO_INFO` as success when counting.

### 11. DatabaseMetaData

`metadata/DatabaseMetadataService` (menu option 10) uses `connection.getMetaData()` to print the product and driver versions, URL, connected user, default isolation level, capability flags (transactions, savepoints, batch updates, supported isolation levels) and, through `getTables`, `getColumns`, `getPrimaryKeys`, `getImportedKeys` and `getIndexInfo`, the structure of a table.

### 12. ResultSetMetaData

`DatabaseMetadataService.printResultSetMetadata(...)` runs `SELECT * FROM <table> LIMIT 5` and uses `ResultSetMetaData` (column count, name, type name, Java class, precision, nullability, auto-increment) to describe the result. It then prints the rows generically, using only the metadata, the way a generic query tool would.

### 13. Exception translation

DAOs throw `SQLException`; `exception/DatabaseExceptionTranslator` converts it using the PostgreSQL SQLState code and always keeps the original exception as the cause.

| SQLState | Meaning | Translated to |
|----------|---------|---------------|
| `23505` | Unique violation | `DuplicateEmployeeException` for the e-mail constraint, otherwise `DatabaseOperationException` |
| `23503` | Foreign key violation | `InvalidEmployeeDataException` |
| `23514` | Check violation | `InvalidEmployeeDataException` |
| `23502` | Not-null violation | `InvalidEmployeeDataException` |
| `40001`, `40P01` | Serialization failure, deadlock | `TransactionException` (retryable) |
| other | | `DatabaseOperationException` (SQLState exposed) |

Other exceptions: `EmployeeNotFoundException` (unknown id) and `ConfigurationException` (missing configuration). All extend the unchecked `EmployeeManagerException`.

### 14. Flyway database migrations

`config/DatabaseInitializer.migrate(...)` runs Flyway against the pool with `classpath:db/migration`. Flyway applies scripts that have not run yet, in version order, and records each one (with a checksum) in `flyway_schema_history`. An applied script must never be edited; add a new `V6__...sql` instead. The application user owns the database, so it is allowed to create the tables. See Step 8 of the IntelliJ section for verification queries.

### 15. Logging

SLF4J with Logback, configured in `src/main/resources/logback.xml`.

- Logs are written to `logs/employee-manager.log` (daily rolling, 7 days kept). The `logs/` folder is git-ignored.
- Console logging is **off by default**, so log lines do not interleave with the interactive menu. Set `CONSOLE_LOG_LEVEL` (for example `INFO`) to also see logs on stderr; `APP_LOG_LEVEL` controls the application loggers.
- Logged events include startup and shutdown, pool creation, Flyway results, create/update/delete operations, transaction start/commit/rollback, batch chunks and translated exceptions.
- The database password is never logged: `AppConfig.toString()` prints `password=****`, and the JDBC URL contains no credentials.

---

## Application Workflow

1. `Main.main` starts and logs the startup.
2. `AppConfig.fromEnvironment()` loads configuration from environment variables, then `.env`, then defaults. A missing `DB_PASSWORD` stops the program with a clear message.
3. `DataSourceFactory` initializes the HikariCP pool.
4. The pool opens its first connection, which verifies that PostgreSQL is reachable. If it is not, the program prints a hint and exits with code 1.
5. `DatabaseInitializer` runs the Flyway migrations.
6. `ApplicationContext` creates the DAOs, services, demos and menu by constructor injection.
7. `ConsoleMenu` displays the main menu.
8. The user selects an operation.
9. The service layer validates the input and starts a transaction (or a read) through `TransactionManager`.
10. The DAO executes SQL with JDBC `PreparedStatement`s on the supplied connection.
11. Results are mapped to model objects and printed; application exceptions are shown as readable messages and the menu continues.
12. Connections, statements and result sets are closed by try-with-resources; connections go back to the pool.
13. On exit, `ApplicationContext.close()` shuts the pool down and the shutdown is logged.

```mermaid
sequenceDiagram
    actor U as User
    participant M as Main
    participant C as AppConfig
    participant P as HikariCP pool
    participant F as Flyway
    participant X as ApplicationContext
    participant UI as ConsoleMenu
    participant S as Service
    participant T as TransactionManager
    participant D as DAO
    participant DB as PostgreSQL

    M->>C: fromEnvironment()
    C-->>M: configuration
    M->>X: new ApplicationContext(config)
    X->>P: create pool
    P->>DB: open first connection
    X->>F: migrate(dataSource)
    F->>DB: apply pending V*.sql scripts
    X->>X: wire DAOs, services, menu
    M->>UI: run()
    loop until Exit
        U->>UI: menu choice and input
        UI->>S: call service method
        S->>T: inTransaction(operation, work)
        T->>P: getConnection()
        T->>DB: setAutoCommit(false)
        T->>D: work.execute(connection)
        D->>DB: PreparedStatement
        DB-->>D: ResultSet or update count
        T->>DB: commit() or rollback()
        T->>P: close() returns the connection
        S-->>UI: result or exception
        UI-->>U: formatted output
    end
    U->>UI: 0 (Exit)
    M->>X: close()
    X->>P: close pool
```

---

## Troubleshooting

| Problem | Likely cause | Solution |
|---------|--------------|----------|
| `Could not start the application: Connection refused` | PostgreSQL is not running, or `DB_HOST` / `DB_PORT` is wrong | Start PostgreSQL (the Windows service, or `docker compose up -d postgres`). Check `DB_HOST` and `DB_PORT`. Details are in `logs/employee-manager.log`. |
| `password authentication failed for user "emp_app"` | `DB_PASSWORD` differs from the role's password; or, with Docker, the volume was created with an older password | Local: `ALTER ROLE emp_app PASSWORD 'new_password';` and update `.env`. Docker: see "Existing Docker volume retaining old credentials" below. |
| `database "employee_db" does not exist` (or `employee_db_test`) | The databases were not created | Local: run the `CREATE DATABASE` statements from Step 3. Docker: the init script did not run (see volume row below). |
| `Configuration problem: DB_PASSWORD is not set` | `.env` missing, or IntelliJ's working directory is not the project root | Create `.env` from `.env.example`; set **Working directory** in the run configuration; or set `DB_PASSWORD` as a run-configuration environment variable. |
| Port 5432 already in use | A local PostgreSQL already occupies the port, and Docker tries to publish the same one | Set `DB_PORT=5433` in `.env`, then `docker compose up -d postgres`. Remember that a locally run application then connects to 5433, the Docker database. |
| Flyway migration failure | A script has an SQL error; an applied script was edited (checksum mismatch); or the role cannot create tables | Read the Flyway message in `logs/employee-manager.log`. Never edit an applied script, add a new `V6__...sql`. In a disposable development database, drop and recreate it (or `docker compose down -v`). Confirm `emp_app` owns the database. |
| Maven dependency resolution errors | No internet or proxy, corrupted `~/.m2`, or a repository outage | Check connectivity and proxy settings; run `mvn clean install -U` to force updates; delete the affected folder under `~/.m2/repository` and retry. |
| Java version mismatch (`release version 25 not supported`, `invalid target release: 25`) | Maven or IntelliJ is using an older JDK | `java -version` and `mvn -version` must show 25. Set `JAVA_HOME` to JDK 25; set the Project SDK and the Maven importer JDK in IntelliJ. |
| Docker container unhealthy | PostgreSQL failed to start, for example because of a bad volume, a missing variable or a port clash | `docker compose logs postgres` and read the first error. Verify `.env`. Free the port or change `DB_PORT`. As a last resort, `docker compose down -v` (deletes data). |
| Application cannot resolve hostname `postgres` | The application is running on the host, not inside Docker; the name `postgres` exists only inside the Compose network | On the host use `DB_HOST=localhost` and the published `DB_PORT`. Use `postgres` only for the container, which `docker compose --profile app run --rm app` configures for you. |
| Environment variables not loading in IntelliJ | IntelliJ does not read `.env` files by itself; the working directory is wrong | Set the **Working directory** to the project root (the application reads `.env` from there), or enter the variables in **Run > Edit Configurations > Environment variables**. |
| Existing Docker volume retaining old credentials | Init scripts and passwords are applied only when the volume is first created | Either `ALTER ROLE emp_app PASSWORD '...'` inside the container to match `.env`, or recreate the volume with `docker compose down -v` (permanently deletes the data) and start again. |
| Integration tests are skipped | No database reachable or `DB_PASSWORD` missing | Start PostgreSQL, create `employee_db_test`, set the variables, and rerun. `TEST_REQUIRE_DB=true` turns skipping into a failure. |
| No menu input when using `mvn exec:java` | Standard input is not attached | Run from a real terminal, or use IntelliJ's Run window. |
| `bad interpreter` or `^M` error from the init script on Windows | Line endings were converted to CRLF | `.gitattributes` forces LF for `*.sh`; re-clone, or convert the file with `dos2unix`. |

---

## Future Enhancements

The following are ideas for future work and are **not** implemented in the current version:

- REST API using Spring Boot on top of the existing service layer.
- Authentication and authorization.
- Pagination in the database layer for all listings (the console currently pages with `LIMIT`/`OFFSET`).
- Advanced employee search (by name, salary range, joining date).
- Connection pool metrics exposed to a monitoring system.
- CI/CD pipeline that builds the project and runs the tests against a PostgreSQL service.
- Cloud deployment.
- Monitoring and observability (metrics, structured logs, tracing).
- Testcontainers so the integration tests start their own PostgreSQL.

---

## Author and Repository Information

| | |
|---|---|
| **Author** | Deepanshu Kaushik |

### Contributing

Contributions are welcome. Fork the repository, create a feature branch, keep changes covered by tests (`mvn clean test` against a local PostgreSQL), and open a pull request describing the change. Please do not commit `.env` or any credentials.

### License

This project is licensed under the MIT License. See the [LICENSE](LICENSE) file for details.
