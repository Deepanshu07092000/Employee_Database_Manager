-- V1: Department table.
-- GENERATED ALWAYS AS IDENTITY is the modern PostgreSQL replacement for SERIAL:
-- the database owns the key and rejects manual values unless explicitly overridden.
CREATE TABLE department (
    department_id   INTEGER GENERATED ALWAYS AS IDENTITY,
    department_name VARCHAR(100) NOT NULL,
    location        VARCHAR(100),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_department PRIMARY KEY (department_id),
    CONSTRAINT uq_department_name UNIQUE (department_name)
);

COMMENT ON TABLE department IS 'Organisational departments that employees belong to';
