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

`application.yaml` mặc định dùng backend port 8081 và Return URL local cùng port. Nếu đổi `PORT`, đặt `VNPAY_RETURN_URL` tương ứng. Frontend local dùng `VITE_API_BASE_URL=/api/v1` và Vite proxy tới port 8081; không đưa Hash Secret vào biến `VITE_*`. Hướng dẫn demo HTTPS qua frontend proxy: `CLOUDFLARE_TUNNEL_SETUP.md`.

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
$env:VITE_API_BASE_URL = '/api/v1'
npm ci
npm run dev
```

### IntelliJ IDEA

Mở Run/Debug Configurations của `CinemaApplication` hoặc Gradle `bootRun`. Trong **Environment variables**, nhập `SPRING_PROFILES_ACTIVE`, `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `JWT_SECRET`, `PORT`, `VNPAY_ENABLED`, `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET`, `VNPAY_RETURN_URL`, `VNPAY_FRONTEND_RESULT_URL`. Không dùng `.env` như nguồn tự động. Kiểm tra datasource trỏ `localhost`, không phải Supabase, trước khi bấm Run.

## Return URL và IPN URL

- Browser Return URL: `http://localhost:8081/api/v1/payments/vnpay/return` khi backend port 8081. Return có chữ ký hợp lệ được xử lý bằng cùng transaction như IPN; khi thanh toán thành công, booking/ghế/vé được cập nhật trước khi chuyển về `/payment/result`.
- Server IPN URL: `https://<PUBLIC_HOST>/api/v1/payments/vnpay/ipn`. VNPAY yêu cầu HTTPS public để gọi server-to-server. Localhost không nhận được IPN từ VNPAY.

Kiểm tra trong **VNPAYGW SIT Testing → Cấu hình IPN URL** rằng Terminal Code khớp `VNPAY_TMN_CODE` của môi trường QA và URL đang lưu trỏ đến endpoint IPN backend ở trên. `/payment/result` là trang frontend cho người dùng, **không phải IPN URL**. Quick Tunnel có hostname mới mỗi lần tạo; URL của tunnel cũ không còn là callback hợp lệ sau khi tunnel dừng. Chỉ cập nhật cấu hình merchant khi backend QA dùng database tách biệt và endpoint HTTPS đích đã chạy, rồi thử GET không chữ ký để xác nhận endpoint trả `RspCode=97` trước khi tạo giao dịch mới.

Để thử local khi tunnel tắt, giữ `VNPAY_RETURN_URL=http://localhost:8081/api/v1/payments/vnpay/return` và `VNPAY_FRONTEND_RESULT_URL=http://localhost:5173/payment/result` trong Environment variables của IntelliJ Backend rồi khởi động lại Backend. Mở frontend ở `http://localhost:5173`, tạo booking mới và hoàn tất Sandbox trong cùng trình duyệt; Return hợp lệ sẽ cập nhật payment và vé. Nếu khách đóng trình duyệt trước khi Return hoặc callback không hợp lệ, payment có thể vẫn `PENDING`; cần IPN public hoặc đối soát. Khi cần IPN public, dùng `scripts/start-tunnel.ps1` để tunnel tới Vite trên loopback, đặt hai URL theo hostname HTTPS mới, đăng ký IPN URL riêng ở Sandbox merchant portal và khởi động lại Backend. Xem `CLOUDFLARE_TUNNEL_SETUP.md`.

## Kiểm thử thủ công

### Fixture riêng cho browser QA local

`scripts/local/vnpay_browser_qa.sql` tạo phim, phòng, ghế, suất chiếu ngày mai và giá vé mẫu trong **database disposable `cinema_vnpay_qa`**. Script kiểm tra tên database và chỉ chạy qua Unix socket trong container; kết nối TCP hoặc database khác sẽ bị từ chối. Có thể chạy lặp mà không nhân đôi dữ liệu:

```powershell
Get-Content -Raw scripts/local/vnpay_browser_qa.sql | docker exec -i <LOCAL_QA_CONTAINER> psql -U <LOCAL_QA_USER> -d cinema_vnpay_qa -v ON_ERROR_STOP=1
```

Tài khoản member QA phải được tạo riêng trên local. Mọi callback ký thử hoặc thay đổi trạng thái payment trực tiếp trong database QA chỉ xác minh luồng local; chúng **không** chứng minh VNPAY Sandbox E2E. Không dùng script này với Supabase hoặc database dùng chung.

1. Tạo member, phim `NOW_SHOWING`, phòng/ghế, suất chiếu `SCHEDULED` mở bán và giá `ADMIN_APPROVED` + `ACTIVE` trên database local. V9 chỉ tạo phòng, không tạo ghế/suất; không có seed booking giả.
2. Chọn suất và ghế, kiểm tra checkout hiển thị giá backend và đồng hồ hold tối đa 5 phút. Bấm “Thanh toán qua VNPAY”, xác nhận browser chỉ tới `sandbox.vnpayment.vn`.
3. Dùng thông tin test chính thức do VNPAY cấp trong [hướng dẫn Sandbox](https://sandbox.vnpayment.vn/apis/docs/thanh-toan-pay/pay.html), không dùng thẻ thật. Trình duyệt phải quay lại Return URL local; kiểm tra payment `SUCCESS`, booking `PAID`, ghế `CONFIRMED` và vé `ISSUED` trên `/payment/result`. Nếu có IPN public, kiểm tra IPN `RspCode` và không phát vé trùng.
4. Trên PostgreSQL local, đối chiếu bằng `SELECT id, booking_id, method, amount, status, provider_reference, vnp_transaction_no, response_code, transaction_status, paid_at FROM payments ORDER BY id DESC LIMIT 10;`. Không hiển thị Hash Secret.
5. Kiểm tra `SELECT id, booking_code, status, expires_at FROM bookings ORDER BY id DESC LIMIT 10;`, `SELECT booking_id, seat_id, status FROM booking_seats ORDER BY id DESC LIMIT 10;` và `SELECT booking_seat_id, ticket_code, status FROM tickets ORDER BY id DESC LIMIT 10;` trên **database local**. Vé chỉ hợp lệ khi booking `PAID`, seat `CONFIRMED` và ticket `ISSUED`.

## Troubleshooting và đối soát

- **Invalid signature:** kiểm tra TMN Code/Hash Secret đúng cặp, `vnp_` params sắp theo tên và URL encoding giống lúc ký. Không log secret hoặc toàn bộ callback URL. Đảm bảo callback không bị proxy sửa query.
- **IPN không nhận:** xác minh HTTPS public, DNS/tunnel, route GET `/api/v1/payments/vnpay/ipn`, firewall và IPN URL đăng ký với VNPAY. Browser Return có chữ ký xử lý được khi khách quay về, nhưng không xử lý được trường hợp khách đóng trình duyệt.
- **Gateway báo lỗi sau OTP:** ghi mã tra cứu và thời điểm hiển thị, đối chiếu với giờ hết hạn của payment, rồi nhờ VNPAY tra nguyên nhân. IPN URL sai giải thích việc backend không nhận IPN, nhưng riêng lỗi sau OTP không thể quy cho IPN nếu chưa có kết quả tra cứu từ gateway. HTTP 200 của trang lỗi hoặc QUERYDR `99` không chứng minh giao dịch thành công.
- **Amount mismatch (`RspCode=04`):** đối chiếu snapshot `payments.amount` với `vnp_Amount = VND × 100`; không sửa amount của attempt đã tạo.
- **PENDING:** có thể IPN trễ, mất hoặc người dùng đóng tab trước Return. Tra cứu giao dịch qua Merchant portal/QUERYDR theo `provider_reference`, xác minh chữ ký response theo tài liệu, đối chiếu amount/status. **Không cập nhật DB bằng lời xác nhận của người dùng hoặc Return thiếu/sai chữ ký.** `VnpayQueryService` chuẩn bị truy vấn chỉ đọc và xác minh response; chưa có lịch tự động hay API public gọi service này.
- **Đã thu tiền nhưng không có vé:** payment `SUCCESS` với booking `RECONCILIATION_REQUIRED`, hoặc payment `RECONCILIATION_REQUIRED` cho khoản thu thứ hai. Đối chiếu với VNPAY và booking/seat trên local DB; người có thẩm quyền quyết định xử lý thủ công/refund theo chính sách còn `TBD`. Không tự đổi payment thành `FAILED` để xóa dấu vết khoản thu.
- **QUERYDR lỗi hoặc timeout:** giữ nguyên trạng thái, kiểm tra lại Merchant portal và thử truy vấn có kiểm soát. Response cần đúng chữ ký, `vnp_Command`, `vnp_TmnCode`, `vnp_TxnRef` và `vnp_Amount`; một response hợp lệ vẫn cần nhân viên đối chiếu trước khi xử lý tiền/vé. Chưa có scheduler, API admin hoặc quyền reconciliation được phê duyệt.

## Tình trạng xác minh

Automated tests dùng test fixtures và PostgreSQL Testcontainers. Real Sandbox E2E: **NOT TESTED** cho đến khi có giao dịch Sandbox thực tế quay về Return URL và đối chiếu vé của đúng tài khoản. Kiểm tra SIT ngày 27/11/2026 thấy Terminal Code khớp cấu hình QA, nhưng IPN URL đang lưu trỏ tới Quick Tunnel cũ và `/payment/result`; hostname đó không còn bản ghi DNS công khai. Lỗi gateway sau OTP vẫn cần VNPAY giải thích bằng mã tra cứu, không được quy nguyên nhân chỉ từ sai IPN URL. Không chạy migration nào trên Supabase dùng chung.
