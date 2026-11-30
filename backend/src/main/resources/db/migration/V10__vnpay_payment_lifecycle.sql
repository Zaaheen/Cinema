ALTER TABLE bookings DROP CONSTRAINT ck_bookings_status;
ALTER TABLE bookings ADD CONSTRAINT ck_bookings_status
    CHECK (status IN ('PENDING_PAYMENT', 'PAID', 'CANCELLED', 'EXPIRED', 'RECONCILIATION_REQUIRED'));

ALTER TABLE payments DROP CONSTRAINT ck_payments_status;
ALTER TABLE payments ALTER COLUMN status TYPE VARCHAR(30);
ALTER TABLE payments ADD CONSTRAINT ck_payments_status
    CHECK (status IN ('PENDING', 'SUCCESS', 'FAILED', 'CANCELLED', 'EXPIRED', 'REFUNDED', 'RECONCILIATION_REQUIRED'));
ALTER TABLE payments ADD COLUMN currency VARCHAR(3);
ALTER TABLE payments ADD COLUMN vnp_transaction_no VARCHAR(30);
ALTER TABLE payments ADD COLUMN response_code VARCHAR(10);
ALTER TABLE payments ADD COLUMN transaction_status VARCHAR(10);
ALTER TABLE payments ADD COLUMN bank_code VARCHAR(30);
ALTER TABLE payments ADD COLUMN expires_at TIMESTAMPTZ;
ALTER TABLE payments ADD CONSTRAINT ck_payments_vnpay_fields CHECK (
    method <> 'VNPAY' OR (currency = 'VND' AND provider_reference IS NOT NULL AND expires_at IS NOT NULL AND amount > 0)
);
CREATE UNIQUE INDEX ux_payments_vnpay_reference ON payments (provider_reference)
    WHERE method = 'VNPAY';
CREATE UNIQUE INDEX ux_payments_success_booking ON payments (booking_id)
    WHERE status = 'SUCCESS';
CREATE UNIQUE INDEX ux_payments_vnp_transaction_no ON payments (vnp_transaction_no)
    WHERE vnp_transaction_no IS NOT NULL AND status IN ('SUCCESS', 'RECONCILIATION_REQUIRED');
