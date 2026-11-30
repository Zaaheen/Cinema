-- Checkout snapshots are immutable once a VNPAY payment attempt exists.
-- Existing ticket-only bookings retain their original totals.
ALTER TABLE bookings
    ADD COLUMN combo_subtotal NUMERIC(12, 2) NOT NULL DEFAULT 0,
    ADD COLUMN points_discount_amount NUMERIC(12, 2) NOT NULL DEFAULT 0;

ALTER TABLE bookings
    ADD CONSTRAINT ck_bookings_checkout_amounts
    CHECK (combo_subtotal >= 0 AND points_discount_amount >= 0
           AND total_amount = subtotal - discount_amount - points_discount_amount + combo_subtotal);

ALTER TABLE bookings DROP CONSTRAINT ck_bookings_status;
ALTER TABLE bookings ADD CONSTRAINT ck_bookings_status
    CHECK (status IN ('PENDING_PAYMENT', 'PAID', 'CANCELLED', 'EXPIRED',
                     'RECONCILIATION_REQUIRED', 'REFUND_PENDING', 'REFUNDED'));

CREATE TABLE booking_combos (
    id BIGSERIAL PRIMARY KEY,
    booking_id BIGINT NOT NULL REFERENCES bookings (id),
    combo_id BIGINT NOT NULL REFERENCES combos (id),
    name_snapshot VARCHAR(255) NOT NULL,
    quantity INT NOT NULL,
    unit_price NUMERIC(12, 2) NOT NULL,
    CONSTRAINT ux_booking_combos_booking_combo UNIQUE (booking_id, combo_id),
    CONSTRAINT ck_booking_combos_quantity CHECK (quantity BETWEEN 1 AND 10),
    CONSTRAINT ck_booking_combos_price CHECK (unit_price >= 0)
);

CREATE INDEX ix_booking_combos_booking ON booking_combos (booking_id);

CREATE UNIQUE INDEX ux_booking_promotions_one_per_booking
    ON booking_promotions (booking_id);

CREATE UNIQUE INDEX ux_point_transactions_redeem_booking
    ON point_transactions (booking_id) WHERE type = 'REDEEM';

ALTER TABLE point_transactions DROP CONSTRAINT ck_point_transactions_type;
ALTER TABLE point_transactions ADD CONSTRAINT ck_point_transactions_type
    CHECK (type IN ('EARN', 'REDEEM', 'ADJUST', 'DEBT_REPAYMENT',
                   'EARN_REVERSAL', 'REDEEM_REFUND'));

CREATE UNIQUE INDEX ux_point_transactions_debt_repayment_booking
    ON point_transactions (booking_id) WHERE type = 'DEBT_REPAYMENT';
CREATE UNIQUE INDEX ux_point_transactions_earn_reversal_booking
    ON point_transactions (booking_id) WHERE type = 'EARN_REVERSAL';
CREATE UNIQUE INDEX ux_point_transactions_redeem_refund_booking
    ON point_transactions (booking_id) WHERE type = 'REDEEM_REFUND';

CREATE TABLE member_point_debts (
    id BIGSERIAL PRIMARY KEY,
    member_id BIGINT NOT NULL REFERENCES members (id),
    booking_id BIGINT NOT NULL UNIQUE REFERENCES bookings (id),
    original_points INT NOT NULL,
    remaining_points INT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_member_point_debts_amount
        CHECK (original_points > 0 AND remaining_points BETWEEN 0 AND original_points)
);
CREATE INDEX ix_member_point_debts_member_open
    ON member_point_debts (member_id, id) WHERE remaining_points > 0;

CREATE TABLE booking_cancellations (
    booking_id BIGINT PRIMARY KEY REFERENCES bookings (id),
    cancelled_by_user_id BIGINT NOT NULL REFERENCES users (id),
    reason VARCHAR(500),
    cancelled_at TIMESTAMPTZ NOT NULL,
    refund_amount NUMERIC(12, 2) NOT NULL,
    refund_status VARCHAR(20) NOT NULL,
    refund_reference VARCHAR(120),
    refund_confirmed_by_user_id BIGINT REFERENCES users (id),
    refund_confirmed_at TIMESTAMPTZ,
    CONSTRAINT ck_booking_cancellations_amount CHECK (refund_amount >= 0),
    CONSTRAINT ck_booking_cancellations_status
        CHECK (refund_status IN ('NOT_REQUIRED', 'PENDING', 'CONFIRMED')),
    CONSTRAINT ck_booking_cancellations_confirmation CHECK
        ((refund_status = 'CONFIRMED') = (refund_confirmed_at IS NOT NULL))
);
CREATE INDEX ix_booking_cancellations_pending
    ON booking_cancellations (cancelled_at) WHERE refund_status = 'PENDING';
