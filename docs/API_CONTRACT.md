# API Contract — REST v0

## 1. Quy ước chung
- Base path: `/api/v1`
- JSON UTF-8; ngày giờ dạng ISO-8601; tiền dạng decimal.
- Phản hồi thành công đề xuất:
```json
{
  "success": true,
  "message": "OK",
  "data": {},
  "timestamp": "2026-01-01T10:00:00+07:00"
}
```
- Phản hồi lỗi đề xuất:
```json
{
  "success": false,
  "message": "Dữ liệu không hợp lệ",
  "errors": [{"field": "email", "message": "Email không hợp lệ"}],
  "timestamp": "2026-01-01T10:00:00+07:00"
}
```
- Mã trạng thái: `200` đọc/cập nhật thành công; `201` tạo mới; `204` xóa thành công không body; `400` validation/nghiệp vụ sai; `401` chưa xác thực; `403` không đủ quyền; `404` không tìm thấy; `409` xung đột trạng thái/ghế; `500` lỗi ngoài dự kiến.
- Các endpoint được đánh dấu `IMPLEMENTED` mô tả contract hiện hành. Phần nào còn là đề xuất hoặc `TBD` phải được giữ nhãn đó; schema được mô tả trong `ERD.md` và source of truth của database là Flyway migrations.

## 2. Xác thực và tài khoản
| Method | Endpoint | Quyền | Mục đích |
|---|---|---|---|
| POST | `/auth/register` | Public | Đăng ký thành viên |
| POST | `/auth/login` | Public | Đăng nhập, trả access token và set refresh cookie |
| POST | `/auth/refresh` | Public (cookie) | Làm mới access token bằng refresh cookie |
| POST | `/auth/logout` | Public (cookie) | Thu hồi refresh token và xóa cookie |
| GET | `/auth/csrf` | Public | Bootstrap CSRF cookie and response token for refresh/logout |
| GET | `/auth/me` | Auth | Thông tin tài khoản đang đăng nhập |
| GET | `/members/me` | Member | Xem hồ sơ |
| PATCH | `/members/me` | Member | Cập nhật hồ sơ |
| POST | `/members/me/change-password` | Member | Đổi mật khẩu |
| GET | `/members/me/point-transactions?from=&to=&type=` | Member | TBD — endpoint kế hoạch chưa triển khai; trang hiện lọc lịch sử từ `/members/me/points` phía client |
| GET | `/members/me/bookings` | Member | Danh sách đơn của mình, mới nhất trước |

**Cơ chế đã chốt:** JWT HS256 cho access token (mặc định 15 phút, giữ trong bộ nhớ frontend); refresh token opaque (mặc định 7 ngày) lưu hash trong bảng `refresh_tokens` và gửi qua cookie `HttpOnly`, `SameSite=Lax` khi cùng site hoặc `SameSite=None; Secure` khi cross-site. Mỗi lần refresh sẽ thu hồi token cũ và phát token mới (rotation); logout thu hồi token hiện tại. Backend bật CORS credentials cho đúng origin frontend.

**CSRF for cookie refresh/logout:** call `GET /auth/csrf` with credentials first. It sets the `XSRF-TOKEN` cookie and returns `{ "token": "..." }` in `data`; send that response value as the `X-XSRF-TOKEN` header on `POST /auth/refresh` and `POST /auth/logout`. This allows a frontend on a different allowed origin to bootstrap CSRF without reading an API-origin cookie. The browser still sends the cookie with credentials and Spring Security requires the cookie/header match. The CSRF cookie uses the same `SameSite` and `Secure` settings as the refresh cookie, including `SameSite=None; Secure` for cross-site deployment.

**Cập nhật hồ sơ (APPROVED 28/11/2026):** `GET /members/me` và `PATCH /members/me` chỉ cho `MEMBER` đang đăng nhập, trả `MemberProfileResponse` của chính mình: `id`, `username`, `fullName`, `email`, `phone`, `role`, `status`, `memberCode`, `birthDate`, `gender`, `identityNumber`, `address`. `PATCH` nhận `fullName` bắt buộc (1–100 ký tự), cùng `email`, `phone`, `birthDate` (ISO `yyyy-MM-dd`), `gender` (`Nam`, `Nữ`, `Khác`), `identityNumber` (chuỗi tối đa 20 chữ số), `address` (tối đa 255 ký tự). Các trường bổ sung được phép `null` cho tài khoản cũ và được lưu khi thành viên tự nhập; trường bổ sung không gửi thì giữ nguyên, gửi `null` hoặc chuỗi trống thì xóa. Email/số điện thoại trùng trả `409`; dữ liệu sai trả `400`; thiếu xác thực trả `401`, không phải `MEMBER` trả `403`. `identityNumber` chỉ có trong response hồ sơ, không nằm trong response đăng nhập/refresh. `POST /members/me/change-password` nhận `currentPassword` và `newPassword`; mật khẩu mới phải từ 8 đến 72 ký tự, khác mật khẩu hiện tại. Đổi mật khẩu thu hồi toàn bộ refresh token và yêu cầu đăng nhập lại.

## 3. Dữ liệu công khai
| Method | Endpoint | Quyền | Mục đích |
|---|---|---|---|
| GET | `/movies?status=&q=&page=&size=` | Public | Danh sách/tìm kiếm phim |
| GET | `/home` | Public | Dữ liệu banner, phim và suất chiếu cho trang chủ |
| GET | `/movies/{movieId}` | Public | Chi tiết phim |
| GET | `/movies/{movieId}/showtimes?date=` | Public | Suất chiếu theo phim/ngày |
| GET | `/showtimes/{showtimeId}/seat-map` | Public | Sơ đồ ghế chỉ đọc và trạng thái khả dụng |
| GET | `/promotions?active=true` | Public | Khuyến mãi công khai |
| GET | `/promotions/{promotionId}` | Public | Chi tiết khuyến mãi công khai |
| GET | `/ticket-prices?date=YYYY-MM-DD` | Public | Giá vé đã phê duyệt, hiệu lực theo ngày |

**Hành vi catalog đã triển khai:** `GET /movies` trả `PageResponse` với `content`, `page`, `size`, `totalElements`, `totalPages`; chỉ công bố `NOW_SHOWING`/`COMING_SOON`, `q` tìm không phân biệt hoa/thường theo tiêu đề và `status` chỉ lọc trong hai trạng thái công khai đó. Chi tiết phim không tồn tại trả `404`. `GET /promotions` và `GET /promotions/{promotionId}` chỉ công bố promotion `ACTIVE` trong khoảng hiệu lực; mục không công khai trả `404`. `GET /ticket-prices?date=` chỉ công bố rule `ADMIN_APPROVED` + `ACTIVE` hiệu lực ở ngày yêu cầu (hoặc hôm nay theo `Asia/Ho_Chi_Minh`), không tự suy diễn tổng tiền booking. `GET /showtimes/{showtimeId}/seat-map` không ghi dữ liệu và không tiết lộ người đang giữ ghế. Mỗi seat có thêm `unitPrice` (VND, nullable): giá backend hiện tại cho ghế `AVAILABLE`; `null` khi ghế không thể chọn hoặc chưa cấu hình giá. Đây là giá tham khảo trước khi giữ ghế; snapshot trong booking sau khi tạo mới là tổng tiền có thẩm quyền.

**Quy tắc lịch chiếu — APPROVED:** `GET /movies/{movieId}/showtimes?date=YYYY-MM-DD` dùng múi giờ nghiệp vụ `Asia/Ho_Chi_Minh` và chỉ công bố movie có trạng thái `NOW_SHOWING` hoặc `COMING_SOON`; movie không tồn tại hoặc không công khai trả `404`. Ngày đã qua trả danh sách rỗng. Với hôm nay và ngày tương lai, API chỉ trả showtime có `status=SCHEDULED` còn mở bán online; một suất còn mở bán khi `now < startsAt - 30 phút`. Không giới hạn cứng thời gian mở lịch: ngày chưa có lịch chiếu trả danh sách rỗng. Mỗi phần tử trả `id`, `startsAt`, `endsAt`, `roomName`, `status`.

## 4. Đặt vé và thanh toán
| Method | Endpoint | Quyền | Mục đích |
|---|---|---|---|
| POST | `/bookings` | Member | Tạo đơn và giữ ghế tạm trong 5 phút |
| GET | `/bookings/{bookingId}` | Chủ đơn MEMBER | Xem chi tiết đơn |
| GET | `/bookings/{bookingId}/tickets` | Chủ đơn MEMBER | Xem vé đã phát hành |
| POST | `/payments/vnpay/create` | Chủ đơn MEMBER | Tạo hoặc lấy lại payment attempt còn `PENDING` |
| GET | `/payments/{paymentId}` | Chủ payment MEMBER | Trạng thái thực tế và trạng thái booking |
| GET | `/payments/vnpay/return` | Public, VNPAY browser return | Kiểm tra chữ ký/merchant/reference/amount, xử lý kết quả trong transaction như IPN và redirect cố định về frontend |
| GET | `/payments/vnpay/ipn` | Public, VNPAY server callback | Kiểm tra chữ ký và cập nhật payment/booking/ticket trong transaction |

**APPROVED 24/11/2026, cập nhật 27–28/11/2026:** VNPAY Sandbox thay thanh toán mô phỏng; giữ ghế tối đa 5 phút, không vượt thời điểm đóng bán online (`startsAt - 30 phút`), retry payment khi booking còn `PENDING_PAYMENT` và hold hợp lệ. Quyết định ban đầu checkout chỉ có vé đã được mở rộng bởi quyết định combo/promotion/điểm ở mục 7. Nếu VNPAY đã thu tiền nhưng booking/hold không thể hoàn tất, ghi khoản thu và đặt booking `RECONCILIATION_REQUIRED`, không phát hành vé. Khoản thu thứ hai cho cùng booking được lưu với payment status `RECONCILIATION_REQUIRED` để đối soát thủ công. Hoàn tiền VNPAY thực hiện thủ công; không có refund API tự động.

**IMPLEMENTED contract:** `POST /bookings` nhận `{ "showtimeId": 123, "seatIds": [501, 502] }`, không nhận amount/discount từ client. Trả `201` trong `ApiResponse<BookingResponse>` gồm `id`, `bookingCode`, `status`, `showtimeId`, `movieTitle`, `posterUrl`, `roomName`, `startsAt`, `expiresAt`, `subtotal`, `discountAmount`, `totalAmount`, `latestPaymentStatus`, `requiresPaymentReconciliation`, `seats[]`. Mỗi seat gồm `id`, `label`, `seatType`, `unitPrice`, `status`. `GET /bookings/{id}` trả cùng DTO. `GET /members/me/bookings` trả danh sách cùng DTO. `GET /bookings/{id}/tickets` chỉ trả ticket có thật (`id`, `ticketCode`, `seatLabel`, `status`, `issuedAt`). Booking của người khác trả `404`.

**Hiển thị QR vé — IMPLEMENTED 13/12/2026:** khách đặt online chỉ thấy **một QR của đơn** (`bookingCode`, dạng `CB` + 18 hex) ở trang kết quả thanh toán và lịch sử đơn; frontend không hiển thị QR riêng cho từng vé. `bookingCode` chỉ được dùng để xuất trình khi booking `PAID`. Vé giấy được in tại quầy: nhân viên quét/nhập `bookingCode`, backend trả danh sách `ticketCode` đã phát hành, frontend in một phiếu cho mỗi vé với QR riêng. Trang quầy hỗ trợ nhập tay, quét camera (tự dò camera khả dụng), **tải ảnh QR hoặc dán ảnh bằng Ctrl+V**, và **đầu đọc QR/barcode USB** (hoạt động như bàn phím: quét là tự điền mã và tra cứu); đây chỉ là cách nhập mã, không thay đổi API hay trạng thái vé. QR không chứa access token, refresh token hoặc dữ liệu thanh toán. Quy trình quét, kiểm tra trạng thái trên server và chuyển `ISSUED → CHECKED_IN` tại cổng vẫn là **TBD — chưa được duyệt**; endpoint check-in tại quầy hiện chỉ đọc, không đổi trạng thái vé. Schema `tickets.checked_in_at` có sẵn từ V1 được giữ nguyên. Vé `CANCELLED` không hiển thị QR.

**IMPLEMENTED payment contract:** `POST /payments/vnpay/create` nhận `{ "bookingId": 123 }`; trả `200` với `paymentId`, `bookingId`, `status=PENDING`, `paymentUrl`, `expiresAt`. Gửi lại khi attempt còn pending trả cùng `paymentId`; attempt thất bại được retry khi hold còn hiệu lực. `GET /payments/{paymentId}` trả `paymentId`, `bookingId`, `bookingCode`, `status`, `bookingStatus`, `amount`, `currency`, `transactionNo`, `responseCode`, `paidAt`, `expiresAt`, `ticketsIssued`. Payment của người khác trả `404`. Anonymous `401`; role khác MEMBER `403`. VNPAY tắt trả `503 VNPAY_SANDBOX_DISABLED` khi tạo payment.

**IMPLEMENTED state machine:** Booking `PENDING_PAYMENT → PAID` khi IPN hoặc browser Return có chữ ký hợp lệ, cả `vnp_ResponseCode` và `vnp_TransactionStatus` là `00`, hold còn hiệu lực và ghế còn `HELD`; cùng transaction đổi seat thành `CONFIRMED` và tạo một ticket mỗi seat. Booking hết hold được đổi `EXPIRED` và giải phóng seat bởi tác vụ quét mỗi phút, hoặc ngay khi yêu cầu giữ ghế khác cần suất chiếu đó. Callback thành công muộn đổi booking sang `RECONCILIATION_REQUIRED` và không tạo ticket. Payment `PENDING → SUCCESS | FAILED | CANCELLED | EXPIRED | RECONCILIATION_REQUIRED`; sau xác nhận hoàn thủ công payment chuyển `SUCCESS → REFUNDED`. Nếu callback trước báo thất bại rồi callback xác minh sau báo đã thu tiền, payment chuyển `RECONCILIATION_REQUIRED` để không che khoản thu. Callback thất bại không ghi đè payment thành công. Payment đầu tiên đã thu tiền là `SUCCESS`; khoản thu thứ hai có status `RECONCILIATION_REQUIRED`. DB chỉ cho một payment `SUCCESS` mỗi booking và một ticket mỗi booking seat. Theo yêu cầu chủ dự án ngày 25/11/2026, Return có chữ ký VNPAY được xử lý bằng cùng service và khóa transaction như IPN để hỗ trợ localhost khi chưa có IPN public; IPN đến sau không phát vé trùng. Nếu trình duyệt không quay về và IPN không đến, payment vẫn chờ đối soát. IPN trả JSON thuần `{ "RspCode": "00", "Message": "Confirm Success" }`, hoặc `01` unknown reference, `02` đã xử lý, `04` sai amount, `97` sai chữ ký/merchant, `99` dữ liệu callback thiếu/sai. Return redirect `302` về URL frontend đã cấu hình với `paymentId` nếu callback hợp lệ, hoặc `error=invalid_response`.

**VERIFIED local 30/11/2026:** backend `gradlew.bat --no-daemon clean test` pass 146 tests (0 fail, 0 skipped), gồm migration/lifecycle PostgreSQL 16 qua Testcontainers. Frontend CI commands `npm ci`, `npm run test` (28 pass), `npm run lint` (exit 0, warning), `npm run build` thành công. Đây là kết quả local, chưa phải GitHub Actions run.

**Error cases:** request sai schema `400`, showtime/booking không tồn tại `404`, ghế đã giữ hoặc booking không thể thanh toán `409`, chưa xác thực `401`, sai role `403`. Booking/payment ownership được kiểm tra ở service. Các endpoint callback public duy nhất là GET return/IPN; không dùng cookie để thay đổi trạng thái.

**TBD:** hủy sau mốc 2 giờ và tỷ lệ hoàn tương ứng; cơ chế kích hoạt QUERYDR tự động. Các quy tắc còn lại đã được chốt ngày 27/11/2026 ở mục lifecycle bên dưới. Có service QUERYDR chỉ đọc, kiểm tra chữ ký/merchant/reference/amount; service không tự cập nhật trạng thái. Không công bố `POST /bookings/{id}/confirm` hoặc payment mô phỏng ở runtime.

### Payload khởi tạo đơn — ví dụ đề xuất
```json
{
  "showtimeId": 123,
  "seatIds": [501, 502]
}
```
Backend tự xác thực giá vé và tình trạng ghế; không nhận giá/tổng tiền từ frontend. Từ migration V11, checkout có combo, một khuyến mãi và điểm theo mục lifecycle bên dưới.

## 5. Quản trị — ADMIN và EMPLOYEE
Role hiện hành là `ADMIN`, `EMPLOYEE`, `MEMBER` (V3 đổi mã seed `STAFF` thành `EMPLOYEE`). Không có role `MANAGER`; không cấp quyền tương đương nếu chưa có quyết định được duyệt.

| Method | Endpoint | Quyền | Mục đích |
|---|---|---|---|
| GET/POST | `/admin/movies` | ADMIN | Danh sách/tạo phim |
| GET/PATCH | `/admin/movies/{id}` | ADMIN | Xem/sửa phim |
| POST | `/admin/movies/{id}/poster` | ADMIN | Upload poster PNG, JPG/JPEG hoặc WebP (tối đa 5 MiB) |
| POST | `/admin/movies/{id}/banner` | ADMIN | Upload banner ngang PNG, JPG/JPEG hoặc WebP vào `movies.backdrop_url` |
| PATCH | `/admin/movies/{id}/trailer` | ADMIN | Cập nhật/xóa URL YouTube hợp lệ |
| GET | `/admin/genres` | ADMIN | Danh sách genre canonical selectable |
| GET | `/admin/rooms` | ADMIN | Danh sách phòng chiếu thật, gồm `id`, `name`, `status` (kể cả phòng không ACTIVE), sắp theo `name,id` |
| POST | `/admin/rooms` | ADMIN | Tạo phòng trước khi lên lịch chiếu |
| GET | `/admin/rooms/{roomId}` | ADMIN | Xem phòng, trạng thái khóa sơ đồ và danh sách ghế |
| PUT | `/admin/rooms/{roomId}` | ADMIN | Thay tên/trạng thái phòng khi chưa có suất chiếu |
| POST | `/admin/rooms/{roomId}/seats` | ADMIN | Thêm ghế vào phòng khi chưa có suất chiếu |
| PUT | `/admin/rooms/{roomId}/seats/{seatId}` | ADMIN | Thay vị trí, loại, trạng thái ghế khi chưa có suất chiếu |
| GET/POST | `/admin/showtimes` | ADMIN | Danh sách/tạo suất chiếu |
| GET/PATCH | `/admin/showtimes/{id}` | ADMIN | Xem/sửa suất chiếu tương lai không có lịch sử booking |
| POST | `/admin/showtimes/{id}/cancel` | ADMIN | Hủy suất chiếu đủ điều kiện |
| GET/POST | `/admin/promotions` | ADMIN | Danh sách/tạo khuyến mãi |
| GET/PATCH | `/admin/promotions/{id}` | ADMIN | Xem chi tiết/cập nhật khuyến mãi |
| GET | `/staff/members?q=` | EMPLOYEE hoặc ADMIN | Tra cứu thành viên |
| GET | `/staff/bookings?q=&status=&page=&size=` | EMPLOYEE hoặc ADMIN | Tra cứu đơn đặt |
| POST | `/staff/ticket-sales/holds` | EMPLOYEE hoặc ADMIN | Tạo đơn bán tại quầy và giữ ghế |
| GET | `/staff/ticket-sales/{bookingId}` | Người tạo đơn hoặc ADMIN | Xem đơn bán tại quầy |
| POST | `/staff/ticket-sales/{bookingId}/confirm` | Người tạo đơn hoặc ADMIN | Xác nhận thanh toán CASH và phát hành vé |
| POST | `/staff/ticket-sales/{bookingId}/vnpay/create` | Người tạo đơn | Tạo payment VNPAY cho đơn bán tại quầy |
| PUT | `/staff/ticket-sales/{bookingId}/checkout` | Người tạo đơn hoặc ADMIN | Áp dụng combo/khuyến mãi/điểm cho đơn bán tại quầy |
| GET | `/staff/sales-reports/summary?fromDate=&toDate=` | EMPLOYEE hoặc ADMIN | Tổng hợp bán vé của chính nhân viên |
| GET | `/staff/sales-reports/history?fromDate=&toDate=` | EMPLOYEE hoặc ADMIN | Lịch sử đơn bán tại quầy của chính nhân viên |
| GET | `/staff/check-in/{bookingCode}` | EMPLOYEE hoặc ADMIN | Tra cứu đơn theo mã đơn để check-in/in vé |
| POST | `/staff/check-in/{bookingCode}/confirm` | EMPLOYEE hoặc ADMIN | Xác minh điều kiện và trả bộ vé để in tại quầy |
| GET/POST | `/admin/staff` | ADMIN | Tìm kiếm/phân trang và tạo tài khoản EMPLOYEE |
| GET/PUT/DELETE | `/admin/staff/{id}` | ADMIN | Xem/cập nhật; DELETE xóa vĩnh viễn tài khoản chưa có dữ liệu nghiệp vụ tham chiếu |
| GET/PATCH | `/admin/staff/accounts/{userId}/role` | ADMIN | Tra cứu và chuyển vai trò tài khoản theo ID |
| GET | `/admin/reports/revenue?from=&to=` | TBD | Chưa xác nhận contract báo cáo |
| GET | `/admin/reports/tickets?from=&to=` | TBD | Chưa xác nhận contract báo cáo |

**Lưu ý trạng thái:** các dòng `/staff/ticket-sales/**` và `/staff/sales-reports/**` phản ánh code hiện có. Toàn bộ quy tắc quầy/báo cáo trong đoạn dưới đây — quyền ADMIN xem/xác nhận/checkout mọi đơn `COUNTER`, giới hạn ownership của EMPLOYEE, chỉ creator tạo VNPAY kể cả khi caller là ADMIN, xác nhận CASH đồng thời, giữ raw DTO không bọc `ApiResponse`, không override giá, báo cáo `Instant` nửa mở `[fromDate, toDate)` không pagination và ADMIN chỉ xem báo cáo của chính mình, `confirmedCash*` chỉ tính `CASH/SUCCESS`, và `403 EMPLOYEE_NOT_FOUND` khi thiếu hồ sơ nhân viên — đã `APPROVED` ngày 10/12/2026 (chi tiết bên dưới).

**Chuyển vai trò tài khoản — IMPLEMENTED:** `GET /api/v1/admin/staff/accounts/{userId}/role` trả `id`, `username`, `fullName`, `role`, `status`. `PATCH` cùng đường dẫn nhận `{"role":"EMPLOYEE"}` với vai trò `MEMBER`, `EMPLOYEE` hoặc `ADMIN`. Chỉ ADMIN được truy cập. Admin tự đổi vai trò của mình, tài khoản khóa hoặc chọn lại vai trò hiện tại trả 409, ID không tồn tại trả 404. Khi đổi sang MEMBER mà chưa có hồ sơ, hệ thống tạo hồ sơ thành viên. Hồ sơ và lịch sử hiện có được giữ lại khi đổi vai trò. Refresh token bị thu hồi và JWT có vai trò cũ bị từ chối.

**Admin Staff — IMPLEMENTED:** `GET /api/v1/admin/staff?q=&status=&page=&size=` tìm theo username, họ tên, email hoặc điện thoại; `status` nhận `ACTIVE`/`LOCKED`, mặc định phân trang 0/20, tối đa 100 dòng. `POST` tạo user role `EMPLOYEE` với username, mật khẩu, họ tên, email/điện thoại tùy chọn. Mật khẩu được BCrypt hash và không trả trong response. `GET /{id}` trả 404 nếu user không phải nhân viên. `PUT /{id}` cập nhật họ tên, email, điện thoại, trạng thái. Khi khóa, refresh token bị thu hồi. `DELETE /{id}` xóa vĩnh viễn tài khoản nhân viên và refresh token theo khóa ngoại cascade. Nếu tài khoản có hồ sơ thành viên hoặc được dữ liệu nghiệp vụ tham chiếu, trả 409 và giữ tài khoản. JWT của nhân viên được kiểm tra theo trạng thái tài khoản khi xác thực. Các endpoint chỉ cho ADMIN; dữ liệu không hợp lệ trả 400, trùng định danh trả 409, không tìm thấy nhân viên trả 404.

**Admin Room List — IMPLEMENTED:** `GET /api/v1/admin/rooms` trả `ApiResponse<List<AdminRoomResponse>>`, mỗi mục có `id`, `name`, `status`. Danh sách rỗng trả `200` với `data: []`. Chỉ ADMIN được truy cập; anonymous trả `401`, MEMBER/EMPLOYEE trả `403`. Client chỉ cho chọn phòng `ACTIVE` khi tạo/sửa lịch chiếu; backend vẫn xác thực trạng thái phòng khi ghi.

**Admin Room and Seat Configuration — IMPLEMENTED:** `POST /admin/rooms` và `PUT /admin/rooms/{roomId}` nhận đầy đủ `{ "name": "Phòng A", "status": "ACTIVE" }`, với `status` là `ACTIVE` hoặc `INACTIVE`; `name` không rỗng và tối đa 50 ký tự. `GET /admin/rooms/{roomId}` trả `id`, `name`, `status`, `layoutLocked` và `seats[]`. `POST /admin/rooms/{roomId}/seats` và `PUT /admin/rooms/{roomId}/seats/{seatId}` nhận đầy đủ `{ "rowLabel": "A", "seatNumber": 1, "seatType": "STANDARD", "status": "AVAILABLE" }`; hàng gồm 1–5 chữ cái Latin, được chuẩn hóa thành chữ hoa; số ghế là số nguyên dương; loại chỉ `STANDARD`/`VIP`, trạng thái chỉ `AVAILABLE`/`UNAVAILABLE`. Response ghế gồm `id`, `rowLabel`, `seatNumber`, `seatType`, `status`. Tạo trả `201`; đọc/sửa trả `200`; dữ liệu sai `400`; phòng/ghế không thuộc phòng trả `404`; tên/vị trí trùng hoặc phòng đã có bất kỳ suất chiếu nào trả `409` (`ROOM_NAME_CONFLICT`, `SEAT_POSITION_CONFLICT`, `ROOM_LAYOUT_LOCKED`). Tất cả endpoint yêu cầu `ADMIN`; anonymous `401`, role khác `403`. Thao tác tạo/sửa suất chiếu và cấu hình phòng cùng khóa hàng `rooms` trong transaction để ngăn tạo lịch đồng thời với sửa sơ đồ. Không có endpoint xóa ghế/phòng để bảo vệ lịch sử.

**TBD — cần quyết định:** schema hiện chỉ cho `STANDARD`/`VIP`, không có ghế đôi hoặc quy tắc giá/đặt ghế đôi. `UNAVAILABLE` là ghế không bán được (có thể dùng khi chuẩn bị sơ đồ trước lịch chiếu), không lưu lý do bảo trì. Quy tắc thay đổi sơ đồ hoặc ngừng bán từng ghế sau khi phòng đã có suất chiếu cần được duyệt riêng; hiện API chặn để không đổi thông tin vé đã phát hành.

**Ảnh poster/banner phim — IMPLEMENTED:** `POST /api/v1/admin/movies/{id}/poster` và `/banner` nhận `multipart/form-data` với một phần `file`. Chỉ ADMIN; anonymous `401`, role khác `403`, phim không tồn tại `404`. Chấp nhận PNG, JPG/JPEG hoặc WebP với tên và MIME khớp định dạng, kiểm tra chữ ký và cấu trúc ảnh, tối đa 5 MiB, kích thước tối đa 4096 × 4096 và 12 triệu pixel; banner phải là ảnh ngang có tỉ lệ rộng:cao tối thiểu 7:5. PNG/JPEG được giải mã tại backend; WebP được kiểm tra container, frame và kích thước rồi dịch vụ lưu trữ kiểm tra khả năng giải mã. Sai dữ liệu trả `400`. Cloudinary chưa cấu hình trả `503`, lỗi lưu trữ trả `502`. Thành công trả `201` và `ApiResponse<{movieId, posterUrl}>` hoặc `ApiResponse<{movieId, backdropUrl}>`. Banner được lưu ở `movies.backdrop_url`, thay thế banner cũ của phim; `GET /home` trả `backdropUrl` trong phim đang/sắp chiếu. Không thêm hàng vào bảng `banners`; bảng đó dành cho banner nội dung độc lập.

**Trạng thái phim — IMPLEMENTED:** `PATCH /api/v1/admin/movies/{id}` cho phép ADMIN gửi `{"status":"COMING_SOON"}`, `{"status":"NOW_SHOWING"}` hoặc `{"status":"STOPPED"}`; có thể chuyển giữa ba trạng thái theo cả hai chiều. Trường bị bỏ qua giữ nguyên giá trị cũ; `null`, kiểu khác chuỗi hoặc trạng thái khác ba giá trị trên trả `400`. Phim không tồn tại trả `404`; anonymous `401`, MEMBER/EMPLOYEE `403`. Thành công trả `200` với `AdminMovieResponse.status` mới. `STOPPED` loại phim khỏi danh sách phim công khai và các nhóm phim trang chủ, đồng thời làm suất chiếu không mở bán trong sơ đồ ghế. Cập nhật trạng thái phim không đổi trạng thái của suất chiếu đã tạo; nếu cần hủy suất, quản trị viên dùng thao tác hủy suất riêng. API chi tiết phim theo ID hiện vẫn trả phim `STOPPED` nếu ID tồn tại (hành vi hiện có).

**Admin Seat Price PATCH — IMPLEMENTED:** `PATCH /api/v1/admin/seat-prices/{id}` chỉ cho cập nhật quy tắc `origin=ADMIN_APPROVED` với `rowVersion` hợp lệ. ID không tồn tại hoặc thuộc `LEGACY_UNREVIEWED`/`LOCAL_FIXTURE` trả `404`; version cũ trả `409 PRICE_RULE_CHANGED`. Legacy/fixture không được kích hoạt hay chuyển nguồn gốc qua API này. Quy tắc ACTIVE được revise bằng successor và audit hiện có.

**Admin Showtime conflicts — IMPLEMENTED:** Các thao tác tạo/sửa/hủy chỉ dành cho ADMIN. `POST /api/v1/admin/showtimes` và `PATCH /api/v1/admin/showtimes/{id}` trả `409 SHOWTIME_ROOM_CONFLICT` khi vi phạm chính xác exclusion constraint V8. `PATCH`/`POST .../cancel` trả `409 SHOWTIME_NOT_EDITABLE` nếu suất không còn là `SCHEDULED` tương lai, hoặc `409 SHOWTIME_HAS_BOOKING_HISTORY` nếu đã có lịch sử đặt vé. Backend tính khoảng chuẩn bị phòng 15 phút; client không tự áp dụng thêm buffer.

**Bán vé tại quầy — IMPLEMENTED; quy tắc dưới đây APPROVED 10/12/2026.** Nghiệp vụ nền tảng dựa trên `REQ-SALE-01` (SRS 6.9: nhân viên bán vé tại quầy, tra cứu thành viên, không bán ghế đã bán). Các quy tắc dưới đây mô tả đúng hành vi code hiện tại và là quyết định chính thức trong phạm vi đã chốt; các mục `TBD` không liên quan vẫn giữ nguyên ở nơi khác trong tài liệu này.

- `POST /api/v1/staff/ticket-sales/holds` nhận `{ "showtimeId": 123, "seatIds": [501], "customerContact": "0912345678" }`. `customerContact` nullable; nếu có, backend tra member theo phone, email hoặc `memberCode` (không phân biệt hoa/thường cho mã) và trả `404 CUSTOMER_MEMBER_NOT_FOUND` nếu không thấy. Đơn được tạo với `channel=COUNTER`, `member_id` nullable, `created_by_user_id` là nhân viên đang đăng nhập. Ghế được giữ tối đa 5 phút nhưng không vượt `startsAt - 30 phút`. **APPROVED 10/12/2026:** giá do backend tính từ snapshot giá vé, không hỗ trợ override giá/chiết khấu tay tại quầy; checkout chỉ áp dụng combo/khuyến mãi/điểm theo quy tắc đã duyệt. Trả `200` với raw `BookingResponse`, không bọc `ApiResponse` (lỗi vẫn theo `ApiErrorResponse`).
- `GET /api/v1/staff/ticket-sales/{bookingId}` chỉ trả đơn `COUNTER`. **APPROVED 10/12/2026:** ADMIN được xem mọi đơn bán tại quầy, kể cả đơn do nhân viên khác tạo; EMPLOYEE chỉ xem đơn do mình tạo, các trường hợp còn lại trả `404` để không lộ dữ liệu.
- **Quầy chỉ bán phim đã khởi chiếu — IMPLEMENTED 13/12/2026:** `POST /api/v1/staff/ticket-sales/holds` chỉ chấp nhận suất của phim `NOW_SHOWING`; suất của phim `COMING_SOON` hoặc `STOPPED` trả `409 SHOWTIME_NOT_BOOKABLE` và không tạo booking/giữ ghế. Trang bán vé tại quầy lọc bỏ phim `COMING_SOON` ở bước chọn phim; khối "Phim sắp chiếu" trên trang chỉ để hiển thị, không chọn được. Quy tắc công khai ở mục 2 (`GET /showtimes` vẫn trả `NOW_SHOWING`/`COMING_SOON`) **không đổi**, và kênh `ONLINE` giữ nguyên hành vi hiện hành. Booking `COUNTER` đã tạo trước thay đổi không bị ảnh hưởng; `confirm`/`checkout` vẫn theo các quy tắc đã duyệt bên dưới.
- `POST /api/v1/staff/ticket-sales/{bookingId}/confirm` yêu cầu đơn `COUNTER`, `PENDING_PAYMENT`, hold còn hiệu lực và mọi ghế còn `HELD`; backend tạo một payment `CASH/SUCCESS`, chuyển ghế `CONFIRMED`, phát hành một vé `ISSUED` cho mỗi ghế, đặt booking `PAID` và ghi `confirmed_by_user_id`/`confirmed_at`. Nếu khách là member, điểm được ghi một lần qua ledger. **APPROVED 10/12/2026:** ADMIN được xác nhận mọi đơn bán tại quầy, kể cả đơn do nhân viên khác tạo; EMPLOYEE chỉ xác nhận đơn do mình tạo, đơn của nhân viên khác trả `403 NOT_BOOKING_CREATOR`. **APPROVED 10/12/2026 cho xác nhận CASH đồng thời:** request thắng xác nhận thành công; request thua có thể nhận `409 BOOKING_SEATS_NOT_HELD`; không được tạo payment, vé hoặc bút toán điểm trùng. Retry tuần tự sau khi booking đã `PAID` vẫn idempotent: không thêm payment/vé/điểm. Đơn `ONLINE` trả `400 NOT_COUNTER_BOOKING`; hold hết hạn/ghế không còn `HELD`/trạng thái không phải `PENDING_PAYMENT` trả `409`.
- `POST /api/v1/staff/ticket-sales/{bookingId}/vnpay/create` trả raw `CreatePaymentResponse`, không bọc `ApiResponse`. **APPROVED 10/12/2026:** chỉ người tạo đơn được tạo VNPAY; nhân viên khác và ADMIN khác người tạo đều trả `404 BOOKING_NOT_FOUND` như contract hiện hành. Payment dùng chung lifecycle VNPAY ở mục 4: callback hợp lệ chuyển booking `PAID`, phát hành vé và cộng điểm đúng một lần; callback lặp không tạo vé/điểm trùng.
- `PUT /api/v1/staff/ticket-sales/{bookingId}/checkout` trả raw `BookingResponse`, không bọc `ApiResponse`. **APPROVED 10/12/2026:** người tạo đơn hoặc ADMIN được checkout, kể cả ADMIN trên đơn của nhân viên khác, với điều kiện booking còn `PENDING_PAYMENT`, hold còn hiệu lực và chưa có payment attempt; áp dụng cùng quy tắc combo/khuyến mãi/điểm như checkout online. Vi phạm điều kiện trạng thái/hold trả `409 BOOKING_NOT_EDITABLE`; đã có payment attempt trả `409 PAYMENT_ALREADY_STARTED`; nhân viên khác không phải creator trả `404` qua cổng tra cứu đơn quầy.

- **Check-in & in vé tại quầy — IMPLEMENTED 13/12/2026:** `GET /api/v1/staff/check-in/{bookingCode}` tra cứu đơn theo `bookingCode` (không phân biệt hoa/thường) và trả raw `CheckInResponse` gồm `bookingId`, `bookingCode`, `bookingStatus`, `channel`, `movieTitle`, `roomName`, `startsAt`, `endsAt`, `memberName`, `totalAmount`, `ticketCount`, `tickets[]` (`id`, `ticketCode`, `seatLabel`, `seatType`, `status`, `issuedAt`), `window.opensAt`/`window.closesAt` và `checkInOpen`. `POST /api/v1/staff/check-in/{bookingCode}/confirm` chỉ thành công khi booking `PAID`, đang trong cửa sổ check-in và có ít nhất một vé `ISSUED`; trả cùng DTO để frontend in vé. Lỗi: mã sai định dạng `400 INVALID_BOOKING_CODE`; không thấy đơn `404 BOOKING_NOT_FOUND`; chưa thanh toán `409 BOOKING_NOT_PAID`; ngoài cửa sổ `409 CHECK_IN_NOT_OPEN`; không còn vé in được `409 NO_PRINTABLE_TICKETS`. Hai endpoint yêu cầu EMPLOYEE/ADMIN (anonymous `401`, MEMBER `403`), tài khoản phải `ACTIVE`; thiếu hồ sơ nhân viên trả `403 EMPLOYEE_NOT_FOUND`. Thao tác **idempotent và không ghi dữ liệu**: gọi lặp không tạo vé trùng và không đổi `tickets.status`; chuyển `ISSUED → CHECKED_IN` tại cổng vẫn là **TBD**. Cửa sổ check-in cấu hình bằng `CHECK_IN_OPEN_BEFORE` và `CHECK_IN_CLOSE_AFTER_START` (ISO-8601 duration); mặc định mở `PT2H` trước và đóng `PT30M` sau giờ bắt đầu suất chiếu, theo quyết định đã duyệt. Vé `CANCELLED` bị loại khỏi `tickets[]`.
- `GET /api/v1/staff/sales-reports/summary?fromDate=&toDate=` và `GET /api/v1/staff/sales-reports/history?fromDate=&toDate=` trả raw DTO/List, không bọc `ApiResponse`. **APPROVED 10/12/2026:** chỉ trả dữ liệu của chính nhân viên đang đăng nhập, kể cả khi caller là ADMIN (không có báo cáo toàn hệ thống trong PR này). `fromDate`/`toDate` là `Instant` ISO-8601, nullable; khoảng lọc là nửa mở `[fromDate, toDate)`, mặc định đầu/cuối khoảng thời gian hệ thống hỗ trợ khi thiếu một đầu. Nếu cả hai có mặt và `fromDate >= toDate`, API trả `400 INVALID_REPORT_DATE_RANGE` (không còn rơi vào `500`). Summary trả `employeeId`, `employeeName`, `username`, `fromDate`, `toDate`, `totalCreatedBookings`, `createdRevenue`, `totalConfirmedCashBookings`, `confirmedCashRevenue`; chỉ tính booking `COUNTER`/`PAID` có payment `SUCCESS`. Chỉ số theo người tạo lọc `createdAt` và yêu cầu `created_by_user_id`, nên `createdRevenue` gồm cả CASH và VNPAY; chỉ số xác nhận lọc `confirmedAt`, yêu cầu `confirmed_by_user_id` và payment `CASH/SUCCESS`, nên `confirmedCash*` loại trừ VNPAY tại quầy. History trả đơn `COUNTER`/`PAID` của người tạo hoặc người xác nhận, lọc theo `createdAt`, sắp `createdAt` mới nhất trước; không có pagination trong PR này.
- **APPROVED 10/12/2026 — thiếu hồ sơ nhân viên:** nếu tài khoản đăng nhập không tìm thấy hồ sơ nhân viên (`users` theo username), các endpoint quầy/báo cáo (`holds`, xem đơn, confirm, checkout, VNPAY tại quầy, summary, history) trả `403 EMPLOYEE_NOT_FOUND`, không trả `500` và không trả danh sách rỗng. Các endpoint quầy còn kiểm tra tài khoản `ACTIVE` và role `EMPLOYEE`/`ADMIN` theo hành vi hiện hành (`403 EMPLOYEE_ACCOUNT_NOT_ACTIVE`/`EMPLOYEE_ROLE_REQUIRED`); riêng VNPAY tại quầy và báo cáo chỉ chuẩn hóa nhánh thiếu hồ sơ này trong PR này.

**VERIFIED local 11/12/2026:** Toàn bộ backend suite chạy với Testcontainers PostgreSQL 16: 164 tests, 0 failures, 0 errors, 0 skipped. Bộ test bao gồm quyền/ownership nhân viên, checkout/VNPAY, báo cáo, kiểm tra khoảng ngày, migration V11 → V13 và xác nhận CASH đồng thời. Đây là kiểm chứng local, chưa chạy trên Supabase/database dùng chung.

**Lưu ý:** các route quản trị ở đây là bản nháp; phân quyền và CRUD cụ thể phải theo SRS đã được nhóm thống nhất.

**Quản trị khuyến mãi — APPROVED:** chỉ `ADMIN` được gọi các endpoint trên. Request tạo/cập nhật nhận `title`, `description` (nullable), `discountType` (`PERCENT` hoặc `FIXED`), `discountValue`, `startsAt`, `endsAt`, `status` (nullable; khi tạo mặc định `ACTIVE`). `discountValue` phải lớn hơn 0; nếu `discountType=PERCENT` thì không được vượt 100; `endsAt` phải sau `startsAt`. Response trả `id`, các trường request và `status`. Tạo mới trả `201`; đọc/cập nhật thành công trả `200`; request không hợp lệ trả `400`; ID không tồn tại trả `404`. Không có endpoint xóa cứng khuyến mãi.

## 6. Quy tắc backend
- Validate request bằng Bean Validation và kiểm tra nghiệp vụ ở Service.
- Controller chỉ nhận/trả DTO; không trả entity JPA trực tiếp.
- Dùng transaction cho tạo booking, chiếm ghế, ghi payment và giao dịch điểm.
- Giữ ghế tối đa 5 phút; cần cơ chế xử lý đơn hết hạn để giải phóng ghế an toàn.
- Chỉ ghi giao dịch cộng/đổi điểm sau khi trạng thái thanh toán VNPAY thành công theo lifecycle ở mục 7; thao tác phải idempotent để tránh ghi điểm hai lần.
- Xử lý xung đột ghế bằng `409 Conflict`; frontend phải refresh sơ đồ ghế.
- Phân quyền cả ở route và service cho hành động nhạy cảm.
- Không trả password hash, secret, stack trace hoặc thông tin provider nhạy cảm.
- Bổ sung OpenAPI/Swagger; API contract phải được cập nhật khi thay đổi.

## 7. Booking lifecycle với combo, khuyến mãi, hủy/hoàn và điểm — APPROVED 27/11/2026, IMPLEMENTED trên nhánh `codex/booking-lifecycle-combo-promotions`

### Quy tắc tính tiền và trạng thái

- Chỉ chủ đơn `MEMBER` được cập nhật checkout khi booking `PENDING_PAYMENT`, hold chưa hết và **chưa có payment attempt**. Mỗi combo/nước có số lượng 0–10; 0 nghĩa là không chọn. Một đơn tối đa một promotion đang hiệu lực; promotion chỉ giảm trên `subtotal` vé, không giảm combo, không cộng dồn. Phần trăm tính một lần trên tổng tiền vé, mức giảm làm tròn xuống đồng nguyên. **APPROVED 28/11/2026:** mức giảm cố định vượt tiền vé được cắt bằng tiền vé đủ điều kiện; phần vé sau khuyến mãi bằng 0. Đơn có tổng thanh toán bằng 0 vẫn không tạo yêu cầu VNPAY.
- **APPROVED 28/11/2026:** điểm dùng tối đa 20% tiền vé **sau khuyến mãi**, với 1 điểm = 500 VND; không dùng cho combo. Chặn dùng điểm nếu còn nợ điểm. Backend khóa member và trừ lượng điểm đang giữ ở booking chưa thanh toán khác. `total_amount = subtotal - discount_amount - points_discount_amount + combo_subtotal`, nguyên VND và lớn hơn 0. Payment VNPAY dùng chính snapshot tổng này, không làm tròn lại. Tên/giá combo được snapshot vào `booking_combos`.
- Sau khi payment thành công và booking trở thành `PAID`, ghi một `REDEEM` (nếu dùng điểm) và một `EARN` với `floor((subtotal - discount_amount - points_discount_amount) / 20000)`. Callback Return/IPN lặp không được tạo thêm vé hoặc điểm. Điểm mới tự trả nợ cũ trước khi khả dụng.
- `PENDING_PAYMENT → PAID` qua callback hợp lệ; `PENDING_PAYMENT → CANCELLED` khi hủy trước 2 giờ; `PAID → REFUND_PENDING → REFUNDED` khi khách/admin hủy trước 2 giờ rồi admin xác nhận đã hoàn VNPAY thủ công. Tại bước `REFUND_PENDING`, vé và ghế bị `CANCELLED` ngay, lưu `cancelled_at` và số tiền hoàn bằng **100% payment thành công**. **APPROVED 28/11/2026:** điểm cộng còn khả dụng từ đơn này được tạm khóa ngay khi hủy: không tính vào `availablePoints` và backend checkout không cho dùng; `pendingRefundPoints` cho biết số điểm đang chờ đối soát. Bút toán `EARN` vẫn giữ trong lịch sử. `refund_confirmed_at` chỉ ghi sau xác nhận hoàn. Khi `REFUNDED`, hoàn điểm đã dùng, thu hồi điểm đã cộng và phần điểm đã dùng để bù nợ cũ; nếu điểm khả dụng không đủ, giữ số dư khả dụng không âm, ghi nợ điểm để các khoản cộng tiếp theo bù. Không mở bán lại ghế sau khi suất đã bắt đầu.
- `RECONCILIATION_REQUIRED` và khoản thu muộn vẫn cần admin đối soát riêng; luồng xác nhận hoàn này chỉ xử lý payment `SUCCESS` của booking đã được hủy đúng hạn. **TBD:** yêu cầu hủy sau mốc 2 giờ do admin xử lý riêng, mức hoàn chưa chốt nên endpoint hiện trả `409 LATE_CANCELLATION_POLICY_TBD` và không tự đổi trạng thái.

### Endpoint mới

Mọi endpoint trả envelope `ApiResponse` hiện có, trừ callback VNPAY đã mô tả ở trên. Auth cookie/CSRF theo cấu hình hiện có. Request không hợp lệ `400`, chưa đăng nhập `401`, sai role `403`, không thấy tài nguyên hoặc không phải chủ đơn `404`, xung đột trạng thái/tiền/điểm `409`.

| Method | Path dưới `/api/v1` | Quyền | Request → response |
|---|---|---|---|
| GET | `/combos` | public | Combo đang bán `{id,name,description,price,imageUrl,active}` |
| GET | `/admin/combos` | ADMIN | Tất cả combo |
| POST / PUT | `/admin/combos`, `/admin/combos/{id}` | ADMIN | `{name,description,price,imageUrl,active}`; `price` nguyên VND dương; POST `201`, PUT `200` |
| PUT | `/bookings/{id}/checkout` | MEMBER chủ đơn | `{combos:[{comboId,quantity}],promotionId,pointsUsed}`; trả `BookingResponse` gồm `comboSubtotal`, `pointsDiscountAmount`, `promotionId`, `combos` và tổng mới |
| POST / GET | `/bookings/{id}/cancel`, `/bookings/{id}/cancellation` | MEMBER chủ đơn | POST hủy idempotent; GET trả `{bookingId,bookingStatus,refundStatus,refundAmount,cancelledAt,refundConfirmedAt,reason,refundReference}` |
| GET | `/members/me/points` | MEMBER | `{availablePoints,pendingRefundPoints,debtPoints,earnVndPerPoint,redeemVndPerPoint,maxRedeemPercent,history}`; `availablePoints` là số có thể dùng sau khi trừ phần tạm khóa, bằng 0 khi còn nợ |
| POST | `/admin/bookings/{id}/cancel` | ADMIN | `{reason}` bắt buộc, hủy thay trước mốc 2 giờ |
| GET | `/admin/bookings/refunds/pending` | ADMIN | Danh sách hủy đã thanh toán chờ hoàn thủ công |
| POST | `/admin/bookings/{id}/refund-confirmation` | ADMIN | `{amount,refundReference}`; chỉ sau khi thực tế đã hoàn, `amount` phải bằng số tiền đã thu; retry cùng tham chiếu là idempotent |

**VERIFIED** chỉ được ghi sau khi chạy migration/test PostgreSQL và smoke test tương ứng. Admin confirmation là chứng từ thao tác thủ công, không phải lệnh refund API tự động đến VNPAY.

## Lịch phân ca và chấm công — IMPLEMENTED

| Method | Path | Quyền | Hành vi |
| --- | --- | --- | --- |
| GET | `/api/v1/admin/staff-shifts` | ADMIN | Nhận `fromDate`, `toDate` tùy chọn, trả lịch và tổng hợp theo nhân viên. Mặc định là tuần hiện tại. |
| POST | `/api/v1/admin/staff-shifts` | ADMIN | Tạo phân ca từ `employeeId`, `workDate`, `shiftType`, `startTime`, `endTime`, `note`. Trả 201. |
| PUT / DELETE | `/api/v1/admin/staff-shifts/{shiftId}` | ADMIN | Cập nhật ngày, loại ca, giờ, ghi chú hoặc xóa phân ca chưa check-in. |
| GET | `/api/v1/staff/shifts/me` | EMPLOYEE, ADMIN | Lịch của chính tài khoản, cùng bộ lọc ngày như lịch Admin. |
| POST | `/api/v1/staff/shifts/{shiftId}/check-in`, `/api/v1/staff/shifts/{shiftId}/check-out` | EMPLOYEE, ADMIN | Chấm công ca của chính tài khoản. Check-in đúng ngày làm việc theo Asia/Ho_Chi_Minh, không lặp; check-out yêu cầu đã check-in và chưa check-out. |

Các API trả `ApiResponse`. Khoảng ngày có chênh lệch tối đa 31 ngày. `shiftType` nhận `MORNING`, `AFTERNOON`, `EVENING`; giờ mặc định lần lượt 08:00–13:00, 13:00–18:00, 18:00–23:00. Giờ kết thúc phải sau giờ bắt đầu, ghi chú tối đa 255 ký tự. Mỗi nhân viên chỉ có một phân ca cùng ngày và loại ca. Dữ liệu không hợp lệ trả 400, không đủ quyền trả 403, không tìm thấy trả 404, xung đột trả 409.

Kết quả lịch gồm `fromDate`, `toDate`, `shifts`, `employeeSummaries`. Mỗi phân ca có `id`, `employeeId`, `employeeUsername`, `employeeFullName`, `workDate`, `shiftType`, `shiftLabel`, `startTime`, `endTime`, `scheduledMinutes`, `checkInAt`, `checkOutAt`, `workedMinutes`, `attendanceStatus`, `note`. Trạng thái chấm công là `NOT_STARTED`, `CHECKED_IN` hoặc `CHECKED_OUT`.
