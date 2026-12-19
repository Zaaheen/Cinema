
-- V13: Record the employee who confirms counter sale payment.

-- 1. Record the employee who confirms the payment.
ALTER TABLE bookings
    ADD COLUMN confirmed_by_user_id BIGINT
        REFERENCES users(id);

-- 2. Record the confirmation timestamp.
ALTER TABLE bookings
    ADD COLUMN confirmed_at TIMESTAMPTZ;

-- 3. Index for employee confirmation reports.
CREATE INDEX ix_bookings_confirmed_by_user
    ON bookings (confirmed_by_user_id);

-- 4. Index for confirmation time reports.
CREATE INDEX ix_bookings_confirmed_at
    ON bookings (confirmed_at DESC);
