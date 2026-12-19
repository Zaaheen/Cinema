
-- V12: Support counter ticket sales

-- 1. Allow counter bookings without a Member account.
ALTER TABLE bookings
    ALTER COLUMN member_id DROP NOT NULL;

-- 2. Identify the sales channel.
ALTER TABLE bookings
    ADD COLUMN channel VARCHAR(20) NOT NULL DEFAULT 'ONLINE';

-- 3. Record the employee who created the booking.
ALTER TABLE bookings
    ADD COLUMN created_by_user_id BIGINT
        REFERENCES users(id);

-- 4. Validate sales channel.
ALTER TABLE bookings
    ADD CONSTRAINT ck_bookings_channel
    CHECK (channel IN ('ONLINE', 'COUNTER'));

-- 5. Validate booking identity.
ALTER TABLE bookings
    ADD CONSTRAINT ck_bookings_sales_identity
        CHECK (
            (channel = 'ONLINE' AND member_id IS NOT NULL)
                OR
            (channel = 'COUNTER' AND created_by_user_id IS NOT NULL)
            );

-- 6. Index for employee sales history.
CREATE INDEX ix_bookings_created_by_user
    ON bookings (created_by_user_id);

-- 7. Index for sales channel history.
CREATE INDEX ix_bookings_channel_created_at
    ON bookings (channel, created_at DESC);
