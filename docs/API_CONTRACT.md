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
- Endpoint dưới đây là đề xuất thiết kế, cần khớp với ERD và quyết định nghiệp vụ đã duyệt.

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
| GET | `/members/me/point-transactions?from=&to=&type=` | Member | Xem lịch sử điểm |
| GET | `/members/me/bookings` | Member | Danh sách đơn của mình, mới nhất trước |

**Cơ chế đã chốt:** JWT HS256 cho access token (mặc định 15 phút, giữ trong bộ nhớ frontend); refresh token opaque (mặc định 7 ngày) lưu hash trong bảng `refresh_tokens` và gửi qua cookie `HttpOnly`, `SameSite=Lax` khi cùng site hoặc `SameSite=None; Secure` khi cross-site. Mỗi lần refresh sẽ thu hồi token cũ và phát token mới (rotation); logout thu hồi token hiện tại. Backend bật CORS credentials cho đúng origin frontend.

**CSRF for cookie refresh/logout:** call `GET /auth/csrf` with credentials first. It sets the `XSRF-TOKEN` cookie and returns `{ "token": "..." }` in `data`; send that response value as the `X-XSRF-TOKEN` header on `POST /auth/refresh` and `POST /auth/logout`. This allows a frontend on a different allowed origin to bootstrap CSRF without reading an API-origin cookie. The browser still sends the cookie with credentials and Spring Security requires the cookie/header match. The CSRF cookie uses the same `SameSite` and `Secure` settings as the refresh cookie, including `SameSite=None; Secure` for cross-site deployment.

**Cập nhật hồ sơ:** `PATCH /members/me` nhận `fullName`, `email` và `phone`. `POST /members/me/change-password` nhận `currentPassword` và `newPassword`; mật khẩu mới phải từ 8 đến 72 ký tự, khác mật khẩu hiện tại. Đổi mật khẩu thu hồi toàn bộ refresh token và yêu cầu đăng nhập lại.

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
| GET | `/payments/vnpay/return` | Public, VNPAY browser return | Kiểm tra chữ ký/merchant/reference/amount và redirect cố định về frontend |
| GET | `/payments/vnpay/ipn` | Public, VNPAY server callback | Kiểm tra chữ ký và cập nhật payment/booking/ticket trong transaction |

**APPROVED cho feature branch VNPAY Sandbox (24/11/2026):** quyết định mới nhất của chủ dự án thay thanh toán mô phỏng cho checkout này. Giữ ghế tối đa 5 phút, không vượt thời điểm đóng bán online (`startsAt - 30 phút`). Retry payment khi booking còn `PENDING_PAYMENT` và hold hợp lệ. Checkout đầu tiên chỉ tính giá vé từ `PricingService` của backend; không áp dụng combo, promotion hoặc điểm. Nếu VNPAY đã thu tiền nhưng booking/hold không thể hoàn tất, ghi khoản thu và đặt booking `RECONCILIATION_REQUIRED`, không phát hành vé. Khoản thu thứ hai cho cùng booking được lưu với payment status `RECONCILIATION_REQUIRED` để đối soát thủ công. Chưa có refund tự động.

**IMPLEMENTED contract:** `POST /bookings` nhận `{ "showtimeId": 123, "seatIds": [501, 502] }`, không nhận amount/discount từ client. Trả `201` trong `ApiResponse<BookingResponse>` gồm `id`, `bookingCode`, `status`, `showtimeId`, `movieTitle`, `posterUrl`, `roomName`, `startsAt`, `expiresAt`, `subtotal`, `discountAmount`, `totalAmount`, `latestPaymentStatus`, `requiresPaymentReconciliation`, `seats[]`. Mỗi seat gồm `id`, `label`, `seatType`, `unitPrice`, `status`. `GET /bookings/{id}` trả cùng DTO. `GET /members/me/bookings` trả danh sách cùng DTO. `GET /bookings/{id}/tickets` chỉ trả ticket có thật (`id`, `ticketCode`, `seatLabel`, `status`, `issuedAt`). Booking của người khác trả `404`.

**IMPLEMENTED payment contract:** `POST /payments/vnpay/create` nhận `{ "bookingId": 123 }`; trả `200` với `paymentId`, `bookingId`, `status=PENDING`, `paymentUrl`, `expiresAt`. Gửi lại khi attempt còn pending trả cùng `paymentId`; attempt thất bại được retry khi hold còn hiệu lực. `GET /payments/{paymentId}` trả `paymentId`, `bookingId`, `bookingCode`, `status`, `bookingStatus`, `amount`, `currency`, `transactionNo`, `responseCode`, `paidAt`, `expiresAt`, `ticketsIssued`. Payment của người khác trả `404`. Anonymous `401`; role khác MEMBER `403`. VNPAY tắt trả `503 VNPAY_SANDBOX_DISABLED` khi tạo payment.

**IMPLEMENTED state machine:** Booking `PENDING_PAYMENT → PAID` khi IPN hợp lệ, cả `vnp_ResponseCode` và `vnp_TransactionStatus` là `00`, hold còn hiệu lực và ghế còn `HELD`; cùng transaction đổi seat thành `CONFIRMED` và tạo một ticket mỗi seat. Booking hết hold được đổi `EXPIRED` và giải phóng seat bởi tác vụ quét mỗi phút, hoặc ngay khi yêu cầu giữ ghế khác cần suất chiếu đó. IPN thành công muộn đổi booking sang `RECONCILIATION_REQUIRED` và không tạo ticket. Payment `PENDING → SUCCESS | FAILED | CANCELLED | EXPIRED | RECONCILIATION_REQUIRED`; nếu callback trước báo thất bại rồi callback xác minh sau báo đã thu tiền, payment chuyển `RECONCILIATION_REQUIRED` để không che khoản thu. Callback thất bại không ghi đè payment thành công. Payment đầu tiên đã thu tiền là `SUCCESS`; khoản thu thứ hai có status `RECONCILIATION_REQUIRED`. DB chỉ cho một payment `SUCCESS` mỗi booking và một ticket mỗi booking seat. Browser return không đổi state. IPN trả JSON thuần `{ "RspCode": "00", "Message": "Confirm Success" }`, hoặc `01` unknown reference, `02` đã xử lý, `04` sai amount, `97` sai chữ ký/merchant, `99` dữ liệu callback thiếu/sai. Return redirect `302` về URL frontend đã cấu hình với `paymentId` nếu hợp lệ, hoặc `error=invalid_response`.

**Error cases:** request sai schema `400`, showtime/booking không tồn tại `404`, ghế đã giữ hoặc booking không thể thanh toán `409`, chưa xác thực `401`, sai role `403`. Booking/payment ownership được kiểm tra ở service. Các endpoint callback public duy nhất là GET return/IPN; không dùng cookie để thay đổi trạng thái.

**TBD:** thời hạn hủy, refund/hoàn điểm, tỷ lệ điểm, quy tắc promotion/combo và cơ chế kích hoạt QUERYDR tự động vẫn cần quyết định riêng. Có service QUERYDR chỉ đọc, kiểm tra chữ ký/merchant/reference/amount; service không tự cập nhật trạng thái. Không công bố `POST /bookings/{id}/confirm` hoặc payment mô phỏng ở runtime.

### Payload khởi tạo đơn — ví dụ đề xuất
```json
{
  "showtimeId": 123,
  "seatIds": [501, 502]
}
```
Backend tự xác thực giá vé và tình trạng ghế; không nhận giá/tổng tiền từ frontend. Promotion, combo và điểm chưa áp dụng ở checkout này.

## 5. Quản trị — EMPLOYEE/ADMIN
| Method | Endpoint | Quyền đề xuất | Mục đích |
|---|---|---|---|
| GET/POST | `/admin/movies` | ADMIN | Danh sách/tạo phim |
| GET/PATCH | `/admin/movies/{id}` | ADMIN | Xem/sửa phim |
| POST | `/admin/movies/{id}/poster` | ADMIN | Upload poster PNG, JPG/JPEG hoặc WebP (tối đa 5 MiB) |
| POST | `/admin/movies/{id}/banner` | ADMIN | Upload banner ngang PNG, JPG/JPEG hoặc WebP vào `movies.backdrop_url` |
| PATCH | `/admin/movies/{id}/trailer` | ADMIN | Cập nhật/xóa URL YouTube hợp lệ |
| GET | `/admin/genres` | ADMIN | Danh sách genre canonical selectable |
| GET | `/admin/rooms` | ADMIN | Danh sách phòng chiếu thật, gồm `id`, `name`, `status` (kể cả phòng không ACTIVE), sắp theo `name,id`; không tạo hoặc sửa dữ liệu |
| GET/POST | `/admin/showtimes` | ADMIN | Danh sách/tạo suất chiếu |
| GET/PATCH | `/admin/showtimes/{id}` | ADMIN | Xem/sửa suất chiếu tương lai không có lịch sử booking |
| POST | `/admin/showtimes/{id}/cancel` | ADMIN | Hủy suất chiếu đủ điều kiện |
| GET/POST | `/admin/promotions` | ADMIN | Danh sách/tạo khuyến mãi |
| GET/PATCH | `/admin/promotions/{id}` | ADMIN | Xem chi tiết/cập nhật khuyến mãi |
| GET | `/staff/members?q=` | EMPLOYEE/Admin | Tra cứu thành viên |
| GET | `/staff/bookings?q=&status=&page=&size=` | EMPLOYEE/Admin | Tra cứu đơn đặt |
| POST | `/staff/sales` | EMPLOYEE/Admin | Bán vé tại quầy |
| GET/POST/PATCH | `/admin/staff` và `/admin/staff/{id}` | TBD | Chưa xác nhận contract quản lý nhân viên |
| GET | `/admin/reports/revenue?from=&to=` | TBD | Chưa xác nhận contract báo cáo |
| GET | `/admin/reports/tickets?from=&to=` | TBD | Chưa xác nhận contract báo cáo |

**Admin Room List — IMPLEMENTED:** `GET /api/v1/admin/rooms` trả `ApiResponse<List<AdminRoomResponse>>`, mỗi mục có `id`, `name`, `status`. Danh sách rỗng trả `200` với `data: []`. Chỉ ADMIN được truy cập; anonymous trả `401`, MEMBER/EMPLOYEE trả `403`. Client chỉ cho chọn phòng `ACTIVE` khi tạo/sửa lịch chiếu; backend vẫn xác thực trạng thái phòng khi ghi.

**Ảnh poster/banner phim — IMPLEMENTED:** `POST /api/v1/admin/movies/{id}/poster` và `/banner` nhận `multipart/form-data` với một phần `file`. Chỉ ADMIN; anonymous `401`, role khác `403`, phim không tồn tại `404`. Chấp nhận PNG, JPG/JPEG hoặc WebP với tên và MIME khớp định dạng, kiểm tra chữ ký và cấu trúc ảnh, tối đa 5 MiB, kích thước tối đa 4096 × 4096 và 12 triệu pixel; banner phải là ảnh ngang có tỉ lệ rộng:cao tối thiểu 7:5. PNG/JPEG được giải mã tại backend; WebP được kiểm tra container, frame và kích thước rồi dịch vụ lưu trữ kiểm tra khả năng giải mã. Sai dữ liệu trả `400`. Cloudinary chưa cấu hình trả `503`, lỗi lưu trữ trả `502`. Thành công trả `201` và `ApiResponse<{movieId, posterUrl}>` hoặc `ApiResponse<{movieId, backdropUrl}>`. Banner được lưu ở `movies.backdrop_url`, thay thế banner cũ của phim; `GET /home` trả `backdropUrl` trong phim đang/sắp chiếu. Không thêm hàng vào bảng `banners`; bảng đó dành cho banner nội dung độc lập.

**Trạng thái phim — IMPLEMENTED:** `PATCH /api/v1/admin/movies/{id}` cho phép ADMIN gửi `{"status":"COMING_SOON"}`, `{"status":"NOW_SHOWING"}` hoặc `{"status":"STOPPED"}`; có thể chuyển giữa ba trạng thái theo cả hai chiều. Trường bị bỏ qua giữ nguyên giá trị cũ; `null`, kiểu khác chuỗi hoặc trạng thái khác ba giá trị trên trả `400`. Phim không tồn tại trả `404`; anonymous `401`, MEMBER/EMPLOYEE `403`. Thành công trả `200` với `AdminMovieResponse.status` mới. `STOPPED` loại phim khỏi danh sách phim công khai và các nhóm phim trang chủ, đồng thời làm suất chiếu không mở bán trong sơ đồ ghế. Cập nhật trạng thái phim không đổi trạng thái của suất chiếu đã tạo; nếu cần hủy suất, quản trị viên dùng thao tác hủy suất riêng. API chi tiết phim theo ID hiện vẫn trả phim `STOPPED` nếu ID tồn tại (hành vi hiện có).

**Admin Seat Price PATCH — IMPLEMENTED:** `PATCH /api/v1/admin/seat-prices/{id}` chỉ cho cập nhật quy tắc `origin=ADMIN_APPROVED` với `rowVersion` hợp lệ. ID không tồn tại hoặc thuộc `LEGACY_UNREVIEWED`/`LOCAL_FIXTURE` trả `404`; version cũ trả `409 PRICE_RULE_CHANGED`. Legacy/fixture không được kích hoạt hay chuyển nguồn gốc qua API này. Quy tắc ACTIVE được revise bằng successor và audit hiện có.

**Admin Showtime conflicts — IMPLEMENTED:** Các thao tác tạo/sửa/hủy chỉ dành cho ADMIN. `POST /api/v1/admin/showtimes` và `PATCH /api/v1/admin/showtimes/{id}` trả `409 SHOWTIME_ROOM_CONFLICT` khi vi phạm chính xác exclusion constraint V8. `PATCH`/`POST .../cancel` trả `409 SHOWTIME_NOT_EDITABLE` nếu suất không còn là `SCHEDULED` tương lai, hoặc `409 SHOWTIME_HAS_BOOKING_HISTORY` nếu đã có lịch sử đặt vé. Backend tính khoảng chuẩn bị phòng 15 phút; client không tự áp dụng thêm buffer.

**Lưu ý:** các route quản trị ở đây là bản nháp; phân quyền và CRUD cụ thể phải theo SRS đã được nhóm thống nhất.

**Quản trị khuyến mãi — APPROVED:** chỉ `ADMIN` được gọi các endpoint trên. Request tạo/cập nhật nhận `title`, `description` (nullable), `discountType` (`PERCENT` hoặc `FIXED`), `discountValue`, `startsAt`, `endsAt`, `status` (nullable; khi tạo mặc định `ACTIVE`). `discountValue` phải lớn hơn 0; nếu `discountType=PERCENT` thì không được vượt 100; `endsAt` phải sau `startsAt`. Response trả `id`, các trường request và `status`. Tạo mới trả `201`; đọc/cập nhật thành công trả `200`; request không hợp lệ trả `400`; ID không tồn tại trả `404`. Không có endpoint xóa cứng khuyến mãi.

## 6. Quy tắc backend
- Validate request bằng Bean Validation và kiểm tra nghiệp vụ ở Service.
- Controller chỉ nhận/trả DTO; không trả entity JPA trực tiếp.
- Dùng transaction cho tạo booking, chiếm ghế, ghi payment và giao dịch điểm.
- Giữ ghế tối đa 5 phút; cần cơ chế xử lý đơn hết hạn để giải phóng ghế an toàn.
- Chỉ ghi giao dịch cộng điểm sau khi trạng thái thanh toán mô phỏng đã thành công; thao tác phải idempotent để tránh cộng điểm hai lần.
- Xử lý xung đột ghế bằng `409 Conflict`; frontend phải refresh sơ đồ ghế.
- Phân quyền cả ở route và service cho hành động nhạy cảm.
- Không trả password hash, secret, stack trace hoặc thông tin provider nhạy cảm.
- Bổ sung OpenAPI/Swagger; API contract phải được cập nhật khi thay đổi.
