# Employee Database Manager



---















| Technology | Version | Purpose |
|-----------|---------|---------|


```mermaid
flowchart TB

    end

    UI --> SVC
    SVC --> TM
    SVC --> DAO
    TM --> EXC
```




employee-database-manager/
├── pom.xml
├── Dockerfile
├── docker-compose.yml
├── LICENSE
├── README.md
└── src/
    ├── main/
    │   ├── java/com/example/employeemanager/
    │   │   ├── Main.java                            # entry point
    │   └── resources/
    │       └── logback.xml
```







```mermaid
erDiagram
    DEPARTMENT ||--o{ EMPLOYEE : "employs"
    EMPLOYEE ||--o{ EMPLOYEE_HISTORY : "has transfers"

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




```mermaid

    end
```








```java
    Employee insert(Connection connection, Employee employee) throws SQLException;
    int updateDepartment(Connection connection, long employeeId, int newDepartmentId) throws SQLException;
```



```mermaid
flowchart TD
```












```mermaid
flowchart TD
    F -->|ALL_OR_NOTHING| C
    N --> O
```






















```














