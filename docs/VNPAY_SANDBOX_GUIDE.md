# VNPAY Sandbox — chạy và kiểm thử local

## Phạm vi và an toàn dữ liệu

Feature branch `feature/vnpay-sandbox-payment` dùng PAY API 2.1.0 Sandbox. Chỉ chạy với PostgreSQL local/container hoặc Testcontainers. **Không dùng Supabase dùng chung:** lịch Flyway V4–V7 của project hiện tại khác checkout này; chạy app có thể tự migrate. Không chạy `flyway clean`, `repair`, reset schema hoặc seed trên remote. Chưa có refund tự động hay Production credentials.

## Lấy credentials riêng cho Cinema

Đăng ký tại [VNPAY Sandbox](https://sandbox.vnpayment.vn/devreg/), nhận `vnp_TmnCode` và `vnp_HashSecret` của Cinema. Không dùng credentials từ commit tham khảo hoặc commit credentials vào Git. Tài liệu [PAY 2.1.0](https://sandbox.vnpayment.vn/apis/docs/thanh-toan-pay/pay.html) mô tả tham số, HMAC SHA512, IPN và bảng mã; [QUERYDR](https://sandbox.vnpayment.vn/apis/docs/truy-van-hoan-tien/querydr%26refund.html) dùng để đối soát thủ công khi IPN trễ/mất. Test credentials không được cung cấp trong repository.

## Environment variables

Spring Boot **không tự đọc** `backend/.env.example` hay `.env`. Thiết lập biến môi trường của process backend. `VNPAY_ENABLED=false` là mặc định và backend vẫn khởi động; `true` thiếu TMN Code/Hash Secret sẽ fail fast. Cấu hình ví dụ:

```text
VNPAY_ENABLED=true
VNPAY_TMN_CODE=<MÃ_CINEMA_8_KÝ_TỰ>
VNPAY_HASH_SECRET=<SECRET_CINEMA>
VNPAY_PAYMENT_URL=https://sandbox.vnpayment.vn/paymentv2/vpcpay.html
VNPAY_API_URL=https://sandbox.vnpayment.vn/merchant_webapi/api/transaction
VNPAY_RETURN_URL=http://localhost:8081/api/v1/payments/vnpay/return
VNPAY_FRONTEND_RESULT_URL=http://localhost:5173/payment/result
```

`application.yaml` mặc định dùng backend port 8080. Nếu đặt `PORT=8081`, chỉnh `VNPAY_RETURN_URL` tương ứng. `frontend/.env.example` có `VITE_API_BASE_URL`; chỉnh cùng backend port. Không đưa Hash Secret vào biến `VITE_*`.

### PowerShell

Chạy PostgreSQL local theo `docker-compose.yml`, rồi trong **cùng cửa sổ PowerShell** đặt các biến cho process này. Giá trị dưới đây chỉ là database local của Compose; thay hai placeholder VNPAY bằng credentials riêng, không lưu trong history/screenshot dùng chung:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'local'
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://localhost:5432/cinema'
$env:SPRING_DATASOURCE_USERNAME = 'cinema'
$env:SPRING_DATASOURCE_PASSWORD = 'cinema'
$env:JWT_SECRET = '<LOCAL_SECRET_AT_LEAST_32_BYTES>'
$env:PORT = '8081'
$env:VNPAY_ENABLED = 'true'
$env:VNPAY_TMN_CODE = '<CINEMA_TMN_CODE>'
$env:VNPAY_HASH_SECRET = '<CINEMA_HASH_SECRET>'
$env:VNPAY_RETURN_URL = 'http://localhost:8081/api/v1/payments/vnpay/return'
cd backend
.\gradlew.bat bootRun
```

Ở cửa sổ khác:

```powershell
cd frontend
$env:VITE_API_BASE_URL = 'http://localhost:8081/api/v1'
npm ci
npm run dev
```

### IntelliJ IDEA

Mở Run/Debug Configurations của `CinemaApplication` hoặc Gradle `bootRun`. Trong **Environment variables**, nhập `SPRING_PROFILES_ACTIVE`, `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `JWT_SECRET`, `PORT`, `VNPAY_ENABLED`, `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET`, `VNPAY_RETURN_URL`, `VNPAY_FRONTEND_RESULT_URL`. Không dùng `.env` như nguồn tự động. Kiểm tra datasource trỏ `localhost`, không phải Supabase, trước khi bấm Run.

## Return URL và IPN URL

- Browser Return URL: `http://localhost:8081/api/v1/payments/vnpay/return` khi backend port 8081. Return chỉ xác minh chữ ký và chuyển về `/payment/result`; không phát vé.
- Server IPN URL: `https://<PUBLIC_HOST>/api/v1/payments/vnpay/ipn`. VNPAY yêu cầu HTTPS public để gọi server-to-server. Localhost không nhận được IPN từ VNPAY.

Nếu cần tunnel HTTPS local, phải được chủ dự án cho phép riêng trước khi mở public tunnel/expose backend. Sau khi được phép, map tunnel tới backend local, đăng ký IPN URL ở cấu hình VNPAY và chỉ dùng credentials Sandbox. Tránh expose các endpoint khác; đóng tunnel sau khi thử. Không có tunnel/IPN, Return URL có thể tới trước và UI sẽ giữ trạng thái “Đang xác minh”; không tự suy diễn thành công.

## Kiểm thử thủ công

### Fixture riêng cho browser QA local

`scripts/local/vnpay_browser_qa.sql` tạo phim, phòng, ghế, suất chiếu ngày mai và giá vé mẫu trong **database disposable `cinema_vnpay_qa`**. Script kiểm tra tên database và chỉ chạy qua Unix socket trong container; kết nối TCP hoặc database khác sẽ bị từ chối. Có thể chạy lặp mà không nhân đôi dữ liệu:

```powershell
Get-Content -Raw scripts/local/vnpay_browser_qa.sql | docker exec -i <LOCAL_QA_CONTAINER> psql -U <LOCAL_QA_USER> -d cinema_vnpay_qa -v ON_ERROR_STOP=1
```

Tài khoản member QA phải được tạo riêng trên local. Mọi callback ký thử hoặc thay đổi trạng thái payment trực tiếp trong database QA chỉ xác minh luồng local; chúng **không** chứng minh VNPAY Sandbox E2E. Không dùng script này với Supabase hoặc database dùng chung.

1. Tạo member, phim `NOW_SHOWING`, phòng/ghế, suất chiếu `SCHEDULED` mở bán và giá `ADMIN_APPROVED` + `ACTIVE` trên database local. V9 chỉ tạo phòng, không tạo ghế/suất; không có seed booking giả.
2. Chọn suất và ghế, kiểm tra checkout hiển thị giá backend và đồng hồ hold tối đa 5 phút. Bấm “Thanh toán qua VNPAY”, xác nhận browser chỉ tới `sandbox.vnpayment.vn`.
3. Dùng thông tin test chính thức do VNPAY cấp trong [hướng dẫn Sandbox](https://sandbox.vnpayment.vn/apis/docs/thanh-toan-pay/pay.html), không dùng thẻ thật. Kiểm tra IPN `RspCode`, rồi mở `/payment/result` và bấm “Kiểm tra lại trạng thái” nếu cần.
4. Trên PostgreSQL local, đối chiếu bằng `SELECT id, booking_id, method, amount, status, provider_reference, vnp_transaction_no, response_code, transaction_status, paid_at FROM payments ORDER BY id DESC LIMIT 10;`. Không hiển thị Hash Secret.
5. Kiểm tra `SELECT id, booking_code, status, expires_at FROM bookings ORDER BY id DESC LIMIT 10;`, `SELECT booking_id, seat_id, status FROM booking_seats ORDER BY id DESC LIMIT 10;` và `SELECT booking_seat_id, ticket_code, status FROM tickets ORDER BY id DESC LIMIT 10;` trên **database local**. Vé chỉ hợp lệ khi booking `PAID`, seat `CONFIRMED` và ticket `ISSUED`.

## Troubleshooting và đối soát

- **Invalid signature:** kiểm tra TMN Code/Hash Secret đúng cặp, `vnp_` params sắp theo tên và URL encoding giống lúc ký. Không log secret hoặc toàn bộ callback URL. Đảm bảo callback không bị proxy sửa query.
- **IPN không nhận:** xác minh HTTPS public, DNS/tunnel, route GET `/api/v1/payments/vnpay/ipn`, firewall và IPN URL đăng ký với VNPAY. Browser Return không thay IPN.
- **Amount mismatch (`RspCode=04`):** đối chiếu snapshot `payments.amount` với `vnp_Amount = VND × 100`; không sửa amount của attempt đã tạo.
- **PENDING:** có thể IPN trễ, mất hoặc người dùng đóng tab. Tra cứu giao dịch qua Merchant portal/QUERYDR theo `provider_reference`, xác minh chữ ký response theo tài liệu, đối chiếu amount/status. **Không cập nhật DB bằng browser Return hoặc lời xác nhận của người dùng.** `VnpayQueryService` chuẩn bị truy vấn chỉ đọc và xác minh response; chưa có lịch tự động hay API public gọi service này.
- **Đã thu tiền nhưng không có vé:** payment `SUCCESS` với booking `RECONCILIATION_REQUIRED`, hoặc payment `RECONCILIATION_REQUIRED` cho khoản thu thứ hai. Đối chiếu với VNPAY và booking/seat trên local DB; người có thẩm quyền quyết định xử lý thủ công/refund theo chính sách còn `TBD`. Không tự đổi payment thành `FAILED` để xóa dấu vết khoản thu.
- **QUERYDR lỗi hoặc timeout:** giữ nguyên trạng thái, kiểm tra lại Merchant portal và thử truy vấn có kiểm soát. Response cần đúng chữ ký, `vnp_Command`, `vnp_TmnCode`, `vnp_TxnRef` và `vnp_Amount`; một response hợp lệ vẫn cần nhân viên đối chiếu trước khi xử lý tiền/vé. Chưa có scheduler, API admin hoặc quyền reconciliation được phê duyệt.

## Tình trạng xác minh

Automated tests dùng test fixtures và PostgreSQL Testcontainers. Real Sandbox E2E: **NOT TESTED** nếu chưa có credentials Cinema và HTTPS IPN được duyệt. Không chạy migration nào trên Supabase dùng chung.
