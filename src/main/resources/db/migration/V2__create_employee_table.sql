-- V2: Employee table.
-- Named constraints make PostgreSQL error messages (and our exception translator) easy to interpret.
CREATE TABLE employee (
    employee_id   BIGINT GENERATED ALWAYS AS IDENTITY,
    first_name    VARCHAR(100)   NOT NULL,
    last_name     VARCHAR(100)   NOT NULL,
    email         VARCHAR(255)   NOT NULL,
    salary        NUMERIC(12, 2) NOT NULL DEFAULT 0,
    department_id INTEGER        NOT NULL,
    joining_date  DATE           NOT NULL DEFAULT CURRENT_DATE,
    created_at    TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_employee PRIMARY KEY (employee_id),
    CONSTRAINT uq_employee_email UNIQUE (email),
    CONSTRAINT ck_employee_salary_non_negative CHECK (salary >= 0),
    CONSTRAINT fk_employee_department FOREIGN KEY (department_id)
        REFERENCES department (department_id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT
);

COMMENT ON TABLE employee IS 'Employees; email is unique, salary can never be negative';
