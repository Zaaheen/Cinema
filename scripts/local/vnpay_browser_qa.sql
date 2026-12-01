-- Synthetic browser QA data. Run only on a disposable local database named cinema_vnpay_qa.
\set ON_ERROR_STOP on
BEGIN;
DO $$ BEGIN
  IF current_database() <> 'cinema_vnpay_qa' OR inet_server_addr() IS NOT NULL THEN
    RAISE EXCEPTION 'Refusing to seed outside the isolated local QA database';
  END IF;
END $$;

INSERT INTO movies (title, genre, release_date, duration_minutes, version, synopsis, status, source_key)
SELECT 'Cinema QA — Hành trình ánh sáng', 'Khoa học viễn tưởng',
       (now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::date, 118, '2D',
       'Phim dữ liệu giả dành riêng cho kiểm thử giao diện và đặt vé local.', 'NOW_SHOWING', 'vnpay-phase2-local-qa'
WHERE NOT EXISTS (SELECT 1 FROM movies WHERE source_key = 'vnpay-phase2-local-qa');

INSERT INTO rooms (name, status)
SELECT 'VNPAY Phase 2 QA', 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM rooms WHERE name = 'VNPAY Phase 2 QA');

INSERT INTO seats (room_id, row_label, seat_number, seat_type, status)
SELECT r.id, rows.row_label, numbers.seat_number, rows.seat_type, 'AVAILABLE'
FROM rooms r
CROSS JOIN (VALUES ('A', 'STANDARD'), ('B', 'VIP')) AS rows(row_label, seat_type)
CROSS JOIN generate_series(1, 6) AS numbers(seat_number)
WHERE r.name = 'VNPAY Phase 2 QA'
  AND NOT EXISTS (SELECT 1 FROM seats s WHERE s.room_id = r.id
                  AND s.row_label = rows.row_label AND s.seat_number = numbers.seat_number);

INSERT INTO seats (room_id, row_label, seat_number, seat_type, status)
SELECT r.id, 'C', 1, 'STANDARD', 'UNAVAILABLE' FROM rooms r
WHERE r.name = 'VNPAY Phase 2 QA'
  AND NOT EXISTS (SELECT 1 FROM seats s WHERE s.room_id = r.id AND s.row_label = 'C' AND s.seat_number = 1);

INSERT INTO seat_prices (seat_type, movie_version, movie_version_key, price, valid_from, status, origin)
SELECT input.seat_type, '2D', '2D', input.price,
       (now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::date, 'ACTIVE', 'ADMIN_APPROVED'
FROM (VALUES ('STANDARD', 100000), ('VIP', 150000)) AS input(seat_type, price)
WHERE NOT EXISTS (SELECT 1 FROM seat_prices p WHERE p.seat_type = input.seat_type
                  AND p.movie_version_key = '2D' AND p.origin = 'ADMIN_APPROVED');

INSERT INTO showtimes (movie_id, room_id, starts_at, ends_at, status)
SELECT m.id, r.id,
       (date_trunc('day', now() AT TIME ZONE 'Asia/Ho_Chi_Minh') + interval '1 day 18 hours') AT TIME ZONE 'Asia/Ho_Chi_Minh',
       (date_trunc('day', now() AT TIME ZONE 'Asia/Ho_Chi_Minh') + interval '1 day 20 hours') AT TIME ZONE 'Asia/Ho_Chi_Minh',
       'SCHEDULED'
FROM movies m CROSS JOIN rooms r
WHERE m.source_key = 'vnpay-phase2-local-qa' AND r.name = 'VNPAY Phase 2 QA'
  AND NOT EXISTS (SELECT 1 FROM showtimes s WHERE s.movie_id = m.id AND s.room_id = r.id AND s.status = 'SCHEDULED');

INSERT INTO combos (source_key, name, description, price, active)
SELECT 'vnpay-lifecycle-qa-combo', 'Combo QA Bắp + Nước',
       'Dữ liệu giả để kiểm thử đơn có combo', 30000, TRUE
WHERE NOT EXISTS (SELECT 1 FROM combos WHERE source_key = 'vnpay-lifecycle-qa-combo');

INSERT INTO promotions (title, description, discount_type, discount_value,
                        starts_at, ends_at, status, source_key)
SELECT 'Khuyến mãi QA 10%', 'Dữ liệu giả để đối chiếu thanh toán Sandbox',
       'PERCENT', 10, now() - interval '1 day', now() + interval '7 days',
       'ACTIVE', 'vnpay-lifecycle-qa-promo'
WHERE NOT EXISTS (SELECT 1 FROM promotions WHERE source_key = 'vnpay-lifecycle-qa-promo');
COMMIT;
