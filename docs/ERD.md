# ERD — Schema hiện tại và các quyết định dữ liệu

## 1. Trạng thái
Tài liệu này mô tả schema được tạo bởi Flyway V1–V11; migration là nguồn sự thật cho cấu trúc database. Các quyết định nghiệp vụ được duyệt nằm trong `API_CONTRACT.md`. Không tìm thấy tài liệu SRS riêng trong repository hiện tại, vì vậy không suy diễn yêu cầu từ SRS chưa được cung cấp. Database mục tiêu là PostgreSQL/Supabase theo `PLAN.md`.

## 2. Các thực thể
| Bảng | Trường chính (tóm tắt) | Mục đích |
|---|---|---|
| `users` | `id`, `username`, `password_hash`, `full_name`, `email`, `phone`, `status`, `role_id`, `created_at`, `updated_at` | Tài khoản đăng nhập dùng chung; role phải phản ánh phân quyền đã duyệt |
| `roles` | `id`, `code`, `name` | Role hiện hành sau V3: `ADMIN`, `EMPLOYEE`, `MEMBER`; không có role `MANAGER`. Khách chưa đăng nhập không phải user/role trong schema |
| `members` | `id`, `user_id`, `member_code`, `birth_date`, `gender`, `address`, `identity_number` | Hồ sơ thành viên và thông tin tài khoản theo SRS |
| `point_transactions` | `id`, `member_id`, `booking_id` nullable, `type`, `points_delta`, `description`, `created_at` | Sổ giao dịch cộng/sử dụng điểm; không chỉ lưu mỗi tổng điểm |
| `movies` | `id`, `title`, `genre`, `release_date`, `duration_minutes`, `version`, `cast_text`, `director`, `studio`, `synopsis`, `trailer_url`, `poster_url`, `backdrop_url`, `status` | Danh mục phim, chi tiết và ảnh banner trang chủ |
| `rooms` | `id`, `name`, `status` | Phòng chiếu |
| `seats` | `id`, `room_id`, `row_label`, `seat_number`, `seat_type`, `status` | Sơ đồ ghế; unique `(room_id, row_label, seat_number)` |
| `showtimes` | `id`, `movie_id`, `room_id`, `starts_at`, `ends_at`, `status` | Suất chiếu cụ thể của phim tại phòng |
| `seat_prices` | `id`, `seat_type`, `movie_version` nullable, `price`, `valid_from`, `valid_to` nullable | Giá vé; quy tắc áp dụng giá cần xác nhận |
| `bookings` | `id`, `member_id`, `showtime_id`, `booking_code`, `status`, `subtotal`, `discount_amount`, `points_used`, `points_discount_amount`, `combo_subtotal`, `total_amount`, `created_at`, `expires_at` nullable | Đơn đặt; lưu snapshot tiền vé, khuyến mãi, điểm và combo; hold tối đa 5 phút |
| `booking_seats` | `id`, `booking_id`, `showtime_id`, `seat_id`, `unit_price`, `status` | Ghế thuộc đơn; cần ràng buộc chống bán trùng theo suất |
| `payments` | `id`, `booking_id`, `method`, `amount`, `status`, `provider_reference`, `currency`, VNPAY transaction/response fields, `expires_at`, `created_at` | Payment attempt VNPAY; amount là snapshot bất biến của attempt |
| `promotions` | `id`, `title`, `description`, `starts_at`, `ends_at`, `discount_type`, `discount_value`, `status` | Chương trình khuyến mãi |
| `booking_promotions` | `booking_id`, `promotion_id`, `discount_amount` | Ghi nhận tối đa một khuyến mãi cho booking; chỉ giảm tiền vé |
| `tickets` | `id`, `booking_seat_id`, `ticket_code`, `status`, `issued_at` | Một vé tối đa cho mỗi ghế đã xác nhận |
| `audit_logs` (đề xuất, chưa có trong V1–V11) | `id`, `actor_user_id`, `action`, `entity_type`, `entity_id`, `created_at`, `metadata` | Lưu dấu vết hành động quản trị/đổi trạng thái nhạy cảm |

Các cột hồ sơ trong `members` đã có từ V1 và cho phép `NULL` đối với tài khoản cũ. Hồ sơ thành viên nhận giới tính `Nam`/`Nữ`/`Khác` theo quyết định ngày 28/11/2026; `identity_number` lưu dạng chuỗi để giữ số 0 đầu. Chỉ API hồ sơ của chính thành viên trả các trường này.

Quản trị phòng/ghế dùng schema hiện có của V1: `seat_type` chỉ `STANDARD`/`VIP`, `status` chỉ `AVAILABLE`/`UNAVAILABLE`; không có migration mới. Ghế `UNAVAILABLE` không được bán. API khóa cấu hình phòng/ghế sau khi đã có suất chiếu; chi tiết chính sách thay đổi sau thời điểm này là **TBD — cần quyết định**. Ghế đôi cần mô hình vị trí, số chỗ và quy tắc giá riêng, chưa được duyệt.

## 3. Quan hệ chính
- `roles 1—N users`
- `users 1—0..1 members` (chỉ tài khoản thành viên có hồ sơ `members`; `ADMIN` và `EMPLOYEE` không có hồ sơ thành viên)
- `members 1—N bookings`
- `members 1—N point_transactions`
- `movies 1—N showtimes`
- `rooms 1—N seats` và `rooms 1—N showtimes`
- `showtimes 1—N bookings`
- `bookings 1—N booking_seats`; mỗi `booking_seat` tham chiếu một ghế và một suất chiếu
- `bookings 1—N payments`; nhiều attempt được lưu để retry/đối soát, database giới hạn một payment `SUCCESS` cho mỗi booking
- `bookings 0..1—1 booking_promotions`; mỗi booking áp dụng tối đa một promotion
- `bookings 1—N booking_combos`; mỗi combo xuất hiện tối đa một dòng trên booking, quantity 1–10
- `booking_seats 1—0..1 tickets`; database bảo đảm tối đa một ticket cho mỗi booking seat

## 3a. VNPAY Sandbox và checkout lifecycle — IMPLEMENTED trên feature branch

Migration V10 mở rộng `payments` hiện có: `method=VNPAY`, `provider_reference` là merchant `vnp_TxnRef` duy nhất, thêm `currency`, `vnp_transaction_no`, `response_code`, `transaction_status`, `bank_code`, `expires_at`; `amount` là snapshot bất biến theo payment attempt. Index unique `ux_payments_vnpay_reference` bảo vệ reference, `ux_payments_success_booking` chỉ cho một payment `SUCCESS` mỗi booking, `ux_payments_vnp_transaction_no` chặn trùng giao dịch VNPAY đã thu tiền. Bảng `bookings` có thêm status `RECONCILIATION_REQUIRED`; bảng `payments` có thêm `CANCELLED`, `EXPIRED`, `RECONCILIATION_REQUIRED`.

**APPROVED 24/11/2026, được mở rộng 27–28/11/2026:** giữ ghế tối đa 5 phút; retry attempt khi hold còn hiệu lực; khoản thu muộn hoặc thứ hai phải được lưu và đối soát thủ công, không phát hành vé nếu ghế không còn hợp lệ. Quyết định ban đầu chỉ checkout vé đã được thay bằng lifecycle combo/promotion/điểm ở mục V11 và `API_CONTRACT.md`. Unique `(showtime_id, seat_id)` trên booking seats `HELD`/`CONFIRMED` và unique ticket theo booking seat tiếp tục bảo vệ ghế/vé. V10/V11 bổ sung migration mới, không sửa V1–V9.

## 4. Ràng buộc quan trọng
1. Unique tài khoản: `users.username`, `users.email`, `users.phone` theo V1; kiểm tra ở service giúp trả conflict dễ hiểu, constraint database bảo vệ request đồng thời.
2. Unique ghế trong phòng: `(room_id, row_label, seat_number)`.
3. **Chống bán/đặt trùng ghế:** unique constraint/index hiện hành trên `(showtime_id, seat_id)` bảo vệ booking seat `HELD`/`CONFIRMED`; service giải phóng hold hết hạn trong transaction trước khi cho đặt lại.
4. Không chỉ kiểm tra ghế ở frontend. Backend phải dùng transaction và khóa/ràng buộc database để giải quyết hai yêu cầu đồng thời.
5. Giá vé được snapshot vào `booking_seats.unit_price`; giá combo/tên combo được snapshot ở `booking_combos` để thay đổi giá catalog không sửa booking cũ.
6. Điểm ghi trong `point_transactions`; unique index theo booking và loại giao dịch bảo vệ các thao tác không được ghi lặp. `member_point_debts` lưu phần điểm còn phải thu hồi.
7. Không xóa cứng phim/phòng/khuyến mãi đã có dữ liệu nghiệp vụ liên quan nếu điều đó phá lịch sử; cân nhắc `status`/soft delete.
8. Mọi tiền tệ dùng kiểu decimal phù hợp, không dùng floating point.
9. Thời gian lưu thống nhất; API trả ISO-8601 có timezone. Hiển thị theo múi giờ Việt Nam.
10. **Bảo vệ phòng chiếu — IMPLEMENTED (V8):** PostgreSQL `btree_gist` và exclusion constraint `ex_showtimes_active_room_occupied` ngăn hai suất `SCHEDULED`/`ONGOING` cùng phòng có occupied range giao nhau. Occupied range là `[starts_at, ends_at + 15 phút)`; đúng 15 phút chuyển phòng được phép, ngắn hơn bị từ chối. `FINISHED`/`CANCELLED` không chiếm phòng. Constraint là nguồn bảo vệ cạnh tranh cho insert/update; V8 không tự sửa dữ liệu lịch sử và cần preflight/maintenance window trước deployment.

## 5. Quyết định đã chốt và các mục còn mở
Các quyết định booking/payment/points/promotions đã duyệt được ghi trong `API_CONTRACT.md`; không dùng các mô tả thanh toán mô phỏng ở tài liệu lịch sử làm contract hiện hành. Hiện schema dùng PostgreSQL, hold ghế 5 phút, VNPAY Sandbox, promotion phần trăm hoặc cố định (mỗi booking tối đa một, giảm vé), combo, ledger điểm và bảng ticket riêng.

Các mục còn TBD, không được suy diễn từ schema: chính sách hủy sau 2 giờ và mức hoàn tương ứng; QUERYDR tự động; ghế đôi và quy tắc giá/đặt ghế đôi; lý do/audit cho ghế `UNAVAILABLE`; thay đổi sơ đồ sau khi phòng có suất chiếu. Quy tắc còn lại xem `API_CONTRACT.md`.

### Migration V11 — IMPLEMENTED, VERIFIED local 30/11/2026

`bookings` thêm `combo_subtotal`, `points_discount_amount` và constraint tổng tiền; thêm status `REFUND_PENDING`, `REFUNDED`. `booking_combos` liên kết booking với combo và snapshot `name_snapshot`, `quantity`, `unit_price`; unique `(booking_id, combo_id)` và số lượng 1–10. `booking_promotions` giới hạn một promotion/booking. `point_transactions` thêm loại `DEBT_REPAYMENT`, `EARN_REVERSAL`, `REDEEM_REFUND` và unique theo booking/loại cho các thao tác không được ghi lặp. `member_point_debts` giữ số điểm phải thu hồi còn thiếu, không cho số dư khả dụng âm. `booking_cancellations` giữ người hủy, lý do, số tiền hoàn, trạng thái, thời điểm hủy, thời điểm/admin/tham chiếu xác nhận hoàn. Vé và ghế dùng status `CANCELLED` có sẵn; payment dùng `REFUNDED` có sẵn. Không sửa migration V1–V10.

Kiểm chứng: `backend/gradlew.bat --no-daemon clean test` thành công ngày 30/11/2026 với 146 tests, 0 fail, 0 skipped; bộ migration/lifecycle chạy trên PostgreSQL 16 qua Testcontainers. Đây là kiểm chứng local, không khẳng định migration đã chạy trên Supabase/database dùng chung.
