-- V3: Audit trail of department transfers.
-- Deleting an employee also removes that employee's history (ON DELETE CASCADE).
CREATE TABLE employee_history (
    history_id        BIGINT GENERATED ALWAYS AS IDENTITY,
    employee_id       BIGINT       NOT NULL,
    old_department_id INTEGER,
    new_department_id INTEGER      NOT NULL,
    changed_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    remarks           VARCHAR(500),
    CONSTRAINT pk_employee_history PRIMARY KEY (history_id),
    CONSTRAINT fk_history_employee FOREIGN KEY (employee_id)
        REFERENCES employee (employee_id) ON DELETE CASCADE,
    CONSTRAINT fk_history_old_department FOREIGN KEY (old_department_id)
        REFERENCES department (department_id) ON DELETE RESTRICT,
    CONSTRAINT fk_history_new_department FOREIGN KEY (new_department_id)
        REFERENCES department (department_id) ON DELETE RESTRICT,
    CONSTRAINT ck_history_department_changed
        CHECK (old_department_id IS DISTINCT FROM new_department_id)
);
