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

**Hiển thị QR vé:** frontend tạo QR cục bộ từ đúng `ticketCode` của vé `ISSUED` đã lấy qua API có kiểm tra chủ đơn. QR không chứa access token, refresh token hoặc dữ liệu thanh toán. QR chỉ là cách trình bày mã vé; quy trình quét, kiểm tra trạng thái trên server và chuyển `ISSUED → CHECKED_IN` là **TBD — chưa có endpoint soát vé được duyệt**. Vé `CANCELLED` không hiển thị QR.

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
| POST | `/staff/sales` | EMPLOYEE hoặc ADMIN | Bán vé tại quầy |
| GET/POST | `/admin/staff` | ADMIN | Tìm kiếm/phân trang và tạo tài khoản EMPLOYEE |
| GET/PUT/DELETE | `/admin/staff/{id}` | ADMIN | Xem/cập nhật; DELETE xóa vĩnh viễn tài khoản chưa có dữ liệu nghiệp vụ tham chiếu |
| GET/PATCH | `/admin/staff/accounts/{userId}/role` | ADMIN | Tra cứu và chuyển vai trò tài khoản theo ID |

**Chuyển vai trò tài khoản — IMPLEMENTED:** `GET /api/v1/admin/staff/accounts/{userId}/role` trả `id`, `username`, `fullName`, `role`, `status`. `PATCH` cùng đường dẫn nhận `{"role":"EMPLOYEE"}` với vai trò `MEMBER`, `EMPLOYEE` hoặc `ADMIN`. Chỉ ADMIN được truy cập. Tài khoản khóa hoặc chọn lại vai trò hiện tại trả 409, ID không tồn tại trả 404. Khi đổi sang MEMBER mà chưa có hồ sơ, hệ thống tạo hồ sơ thành viên. Hồ sơ và lịch sử hiện có được giữ lại khi đổi vai trò. Refresh token bị thu hồi và JWT có vai trò cũ bị từ chối.
| GET | `/admin/reports/revenue?from=&to=` | TBD | Chưa xác nhận contract báo cáo |
| GET | `/admin/reports/tickets?from=&to=` | TBD | Chưa xác nhận contract báo cáo |

**Admin Room List — IMPLEMENTED:** `GET /api/v1/admin/rooms` trả `ApiResponse<List<AdminRoomResponse>>`, mỗi mục có `id`, `name`, `status`. Danh sách rỗng trả `200` với `data: []`. Chỉ ADMIN được truy cập; anonymous trả `401`, MEMBER/EMPLOYEE trả `403`. Client chỉ cho chọn phòng `ACTIVE` khi tạo/sửa lịch chiếu; backend vẫn xác thực trạng thái phòng khi ghi.

**Admin Staff — IMPLEMENTED:** `GET /api/v1/admin/staff?q=&status=&page=&size=` tìm theo username, họ tên, email hoặc điện thoại; `status` nhận `ACTIVE`/`LOCKED`, mặc định phân trang 0/20, tối đa 100 dòng. `POST` tạo user role `EMPLOYEE` với username, mật khẩu, họ tên, email/điện thoại tùy chọn. Mật khẩu được BCrypt hash và không trả trong response. `GET /{id}` trả 404 nếu user không phải nhân viên. `PUT /{id}` cập nhật họ tên, email, điện thoại, trạng thái. Khi khóa, refresh token bị thu hồi. `DELETE /{id}` xóa vĩnh viễn tài khoản nhân viên và refresh token theo khóa ngoại cascade. Nếu tài khoản có hồ sơ thành viên hoặc được dữ liệu nghiệp vụ tham chiếu, trả 409 và giữ tài khoản. JWT của nhân viên được kiểm tra theo trạng thái tài khoản khi xác thực. Các endpoint chỉ cho ADMIN; dữ liệu không hợp lệ trả 400, trùng định danh trả 409, không tìm thấy nhân viên trả 404.

**Admin Room and Seat Configuration — IMPLEMENTED:** `POST /admin/rooms` và `PUT /admin/rooms/{roomId}` nhận đầy đủ `{ "name": "Phòng A", "status": "ACTIVE" }`, với `status` là `ACTIVE` hoặc `INACTIVE`; `name` không rỗng và tối đa 50 ký tự. `GET /admin/rooms/{roomId}` trả `id`, `name`, `status`, `layoutLocked` và `seats[]`. `POST /admin/rooms/{roomId}/seats` và `PUT /admin/rooms/{roomId}/seats/{seatId}` nhận đầy đủ `{ "rowLabel": "A", "seatNumber": 1, "seatType": "STANDARD", "status": "AVAILABLE" }`; hàng gồm 1–5 chữ cái Latin, được chuẩn hóa thành chữ hoa; số ghế là số nguyên dương; loại chỉ `STANDARD`/`VIP`, trạng thái chỉ `AVAILABLE`/`UNAVAILABLE`. Response ghế gồm `id`, `rowLabel`, `seatNumber`, `seatType`, `status`. Tạo trả `201`; đọc/sửa trả `200`; dữ liệu sai `400`; phòng/ghế không thuộc phòng trả `404`; tên/vị trí trùng hoặc phòng đã có bất kỳ suất chiếu nào trả `409` (`ROOM_NAME_CONFLICT`, `SEAT_POSITION_CONFLICT`, `ROOM_LAYOUT_LOCKED`). Tất cả endpoint yêu cầu `ADMIN`; anonymous `401`, role khác `403`. Thao tác tạo/sửa suất chiếu và cấu hình phòng cùng khóa hàng `rooms` trong transaction để ngăn tạo lịch đồng thời với sửa sơ đồ. Không có endpoint xóa ghế/phòng để bảo vệ lịch sử.

**TBD — cần quyết định:** schema hiện chỉ cho `STANDARD`/`VIP`, không có ghế đôi hoặc quy tắc giá/đặt ghế đôi. `UNAVAILABLE` là ghế không bán được (có thể dùng khi chuẩn bị sơ đồ trước lịch chiếu), không lưu lý do bảo trì. Quy tắc thay đổi sơ đồ hoặc ngừng bán từng ghế sau khi phòng đã có suất chiếu cần được duyệt riêng; hiện API chặn để không đổi thông tin vé đã phát hành.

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
