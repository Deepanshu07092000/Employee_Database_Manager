-- V4: Indexes for the queries the application actually runs.
-- PostgreSQL does NOT automatically index foreign-key columns, so we add them explicitly.
-- (uq_employee_email and uq_department_name already create unique indexes.)
CREATE INDEX idx_employee_department_id ON employee (department_id);
CREATE INDEX idx_employee_last_name     ON employee (last_name);
CREATE INDEX idx_employee_salary        ON employee (salary);
CREATE INDEX idx_employee_joining_date  ON employee (joining_date);
CREATE INDEX idx_history_employee_id    ON employee_history (employee_id);
CREATE INDEX idx_history_changed_at     ON employee_history (changed_at DESC);
