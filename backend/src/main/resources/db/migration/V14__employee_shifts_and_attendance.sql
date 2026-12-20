CREATE TABLE employee_shifts (
    id BIGSERIAL PRIMARY KEY,
    employee_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    work_date DATE NOT NULL,
    shift_type VARCHAR(20) NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    note VARCHAR(255),
    check_in_at TIMESTAMPTZ,
    check_out_at TIMESTAMPTZ,
    created_by_user_id BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_employee_shift_slot UNIQUE (employee_id, work_date, shift_type),
    CONSTRAINT ck_employee_shifts_type CHECK (shift_type IN ('MORNING', 'AFTERNOON', 'EVENING')),
    CONSTRAINT ck_employee_shifts_time CHECK (end_time > start_time),
    CONSTRAINT ck_employee_shifts_attendance CHECK (check_out_at IS NULL OR check_in_at IS NOT NULL)
);

CREATE INDEX ix_employee_shifts_work_date ON employee_shifts (work_date, shift_type);
CREATE INDEX ix_employee_shifts_employee_date ON employee_shifts (employee_id, work_date);
