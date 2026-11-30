# Cloudflare Quick Tunnel — IntelliJ IDEA trên Windows

Quick Tunnel tạo hostname `*.trycloudflare.com` tạm thời. Chỉ frontend Vite trên `127.0.0.1:5173` được nối với tunnel; Vite chuyển `/api` đến Spring Boot `127.0.0.1:8081`. PostgreSQL không có public endpoint trong cấu hình này. Đây là môi trường demo; người có URL có thể truy cập website.

## 1. Chuẩn bị

1. Cài Node.js/npm, Java 21, PostgreSQL local hoặc container local, và `cloudflared` theo [hướng dẫn Cloudflare](https://developers.cloudflare.com/tunnel/get-started/quick-tunnels/). Kiểm tra trong IntelliJ Terminal:

   ```powershell
   cloudflared --version
   node --version
   npm --version
   ```

2. Dùng **PostgreSQL local/container disposable** cho demo. Nhánh hiện tại có lịch Flyway không tương thích với Supabase dùng chung; Spring Boot có thể tự chạy migration khi khởi động. Kiểm tra `SPRING_DATASOURCE_URL` trỏ `localhost`, không trỏ Supabase production/dùng chung. Xem thêm `docs/VNPAY_SANDBOX_GUIDE.md`.
3. Trong IntelliJ Terminal tại thư mục dự án, cài frontend:

   ```powershell
   cd frontend
   npm ci
   cd ..
   ```

4. Nếu `frontend/.env` đang có `VITE_API_BASE_URL=http://localhost:...`, xóa dòng đó hoặc đặt `VITE_API_BASE_URL=/api/v1`. Script dưới đây ép giá trị relative trong tiến trình Vite. Production tách riêng frontend/backend vẫn có thể đặt `VITE_API_BASE_URL` thành API origin được duyệt khi build.

## 2. Chạy backend bằng IntelliJ IDEA

Mở **Run > Edit Configurations** cho `CinemaApplication` hoặc Gradle `bootRun`. Đặt các biến môi trường của **backend process** theo database local của bạn:

```text
SPRING_PROFILES_ACTIVE=local
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/cinema
SPRING_DATASOURCE_USERNAME=<LOCAL_DB_USER>
SPRING_DATASOURCE_PASSWORD=<LOCAL_DB_PASSWORD>
JWT_SECRET=<LOCAL_SECRET_AT_LEAST_32_BYTES>
PORT=8081
SERVER_ADDRESS=127.0.0.1
JWT_REFRESH_COOKIE_SECURE=true
JWT_REFRESH_COOKIE_SAME_SITE=Lax
CORS_ALLOWED_ORIGINS=http://localhost:5173,http://127.0.0.1:5173,https://<TUNNEL_HOST>
```

Đặt `CORS_ALLOWED_ORIGINS` trong **Run Configuration của backend**, không phải frontend. Các origin cách nhau bằng dấu phẩy, không có dấu `/` cuối. Dù URL browser là cùng origin với Vite, Vite proxy chuyển tiếp header `Origin` của browser sang Spring Boot; vì vậy backend vẫn phải cho phép đúng HTTPS tunnel origin. `changeOrigin` chỉ đổi `Host` của request proxy về backend. Không dùng `*` hay `*.trycloudflare.com`. CSRF vẫn bắt buộc cho `/auth/refresh` và `/auth/logout`: client lấy token qua `/api/v1/auth/csrf` rồi gửi `X-XSRF-TOKEN`.

**Chọn đúng backend/database trước khi thử thao tác ghi:** có thể có đồng thời hai `CinemaApplication` ở 8080 và 8081. Vite proxy của tài liệu này chỉ gửi đến `127.0.0.1:8081`. Trong IntelliJ Terminal, kiểm tra PID:

```powershell
netstat -ano -p tcp | Select-String ':8080|:8081|:5173'
```

Kiểm tra Run Configuration của process 8081 và xác nhận `SPRING_DATASOURCE_URL` là PostgreSQL local/container disposable. Không đăng ký, đặt vé hoặc thử payment nếu process 8081 đang dùng Supabase production/dùng chung. Backend phải khởi động lại sau khi thay đổi `CORS_ALLOWED_ORIGINS`; giữ nguyên tiến trình `cloudflared` đang chạy. Frontend `frontend/.env` và `.env.local` không được đặt `VITE_API_BASE_URL` về `http://localhost:...`; dùng `/api/v1`.

Nếu vẫn thấy `Invalid CORS request`, xem dòng `Cinema runtime:` trong log khởi động backend. Dòng này chỉ in active profiles, port, danh sách origin thực tế và `corsEnvPresent`; không in credentials. Kiểm tra đúng hostname tunnel **hiện tại** có trong danh sách. Với IntelliJ EnvFile, `backend/.env` cũng có thể cung cấp `CORS_ALLOWED_ORIGINS`; một Run Configuration cũ hoặc `.env` còn hostname trước sẽ làm runtime tiếp tục trả 403. Run Configuration có tên `CinemaApplication - Supabase PREP (DO NOT RUN)` trỏ Supabase và không phù hợp cho QA tunnel; tạo cấu hình local riêng trước khi thử thao tác ghi.

`backend/.env.example` chỉ là ví dụ; Spring Boot không tự nạp file `.env`. Không lưu secrets vào Run Configuration được chia sẻ trong Git.

## 3. Khởi chạy tunnel và frontend

Trong **IntelliJ Terminal** tại thư mục dự án:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\start-tunnel.ps1
```

Script gọi `cloudflared tunnel --url http://127.0.0.1:5173`, đọc hostname phát sinh, đặt `TUNNEL_HOST` và `VITE_API_BASE_URL=/api/v1` cho Vite, rồi chạy `npm run dev`. Không chạy `npm run dev` riêng trên cùng port. Mỗi lần chạy có thể nhận hostname mới; dùng URL `Website: https://...` được in ra. Giữ terminal chạy trong suốt buổi demo; `Ctrl+C` để dừng.

Nếu chạy Vite thủ công với một hostname đã biết, đặt `TUNNEL_HOST=<hostname>.trycloudflare.com` trước `npm run dev`. Vite chỉ cho hostname đó và loopback mặc định; `allowedHosts: true` không được dùng. Đổi hostname cần khởi động lại Vite.

## 3a. Kiểm tra CORS qua HTTPS

Thay hostname hiện tại vào `$origin` trong IntelliJ Terminal. Các lệnh GET/OPTIONS sau chỉ đọc và không tạo dữ liệu:

```powershell
$origin = 'https://<TUNNEL_HOST>'
curl.exe -i -H "Origin: $origin" "$origin/api/v1/auth/csrf"
curl.exe -i -X OPTIONS -H "Origin: $origin" -H 'Access-Control-Request-Method: POST' -H 'Access-Control-Request-Headers: Content-Type,X-XSRF-TOKEN,Authorization' "$origin/api/v1/auth/refresh"
curl.exe -i -H 'Origin: https://unlisted.trycloudflare.com' "$origin/api/v1/auth/csrf"
```

Hai lệnh đầu phải có `Access-Control-Allow-Origin` bằng đúng `$origin` và `Access-Control-Allow-Credentials: true`; preflight phải cho phép `X-XSRF-TOKEN`. Lệnh cuối phải bị từ chối `403` và không có `Access-Control-Allow-Origin`. Chỉ thử Register/Login/Booking/VNPAY sau khi đã xác nhận database local.

Vite dev server tự xử lý preflight `OPTIONS` trước khi proxy `/api`, thường trả `204`. Cấu hình `server.cors` của Vite dùng đúng hai local origin và HTTPS `TUNNEL_HOST`; Spring Boot vẫn kiểm tra `Origin` của các request API được proxy. Không bật wildcard CORS trên Vite hoặc backend.

## 4. VNPAY Sandbox qua HTTPS

Chỉ bật Sandbox với merchant credentials riêng của Cinema trong cấu hình IntelliJ backend; không đưa chúng vào frontend hoặc Git. Sau khi script in hostname, đặt trong **backend Run Configuration** và khởi động lại backend:

```text
VNPAY_ENABLED=true
VNPAY_TMN_CODE=<CINEMA_SANDBOX_TMN_CODE>
VNPAY_HASH_SECRET=<CINEMA_SANDBOX_HASH_SECRET>
VNPAY_RETURN_URL=https://<TUNNEL_HOST>/api/v1/payments/vnpay/return
VNPAY_FRONTEND_RESULT_URL=https://<TUNNEL_HOST>/payment/result
```

Trong cổng cấu hình VNPAY Sandbox, đăng ký IPN riêng là `https://<TUNNEL_HOST>/api/v1/payments/vnpay/ipn` nếu cổng merchant cho phép cập nhật. Return URL được gửi trong yêu cầu thanh toán; IPN là server callback độc lập. Browser Return có chữ ký hợp lệ nay xử lý trạng thái bằng cùng service như IPN trước khi redirect; callback lặp không phát vé trùng. Nếu hostname thay đổi, cập nhật hai biến backend và URL IPN rồi khởi động lại backend trước khi thử giao dịch mới. Không sửa merchant credentials.

## 5. Kiểm tra qua URL tunnel thực tế

Mở URL `Website` bằng cửa sổ browser sạch qua HTTPS, trong DevTools > Network xác nhận request API có dạng `https://<TUNNEL_HOST>/api/v1/...`, không có request tới `localhost:8081` hoặc mixed content.

1. Kiểm tra `GET /api/v1/auth/csrf`, Register, Login, refresh sau reload, Logout và Profile. Kiểm tra refresh cookie `HttpOnly; Secure; SameSite=Lax`, CSRF cookie `Secure`, `POST /auth/refresh`/`logout` thiếu `X-XSRF-TOKEN` bị từ chối, và Profile yêu cầu bearer token. Dùng tài khoản demo local.
2. Kiểm tra Movie, Showtime, sơ đồ ghế, chọn ghế và Booking trên dữ liệu local. Hai người cùng chọn một ghế không được tạo hai booking hợp lệ. Dữ liệu mẫu có thể tạo trong database disposable theo `docs/VNPAY_SANDBOX_GUIDE.md`.
3. Nếu có VNPAY Sandbox credentials, thử thanh toán Sandbox. Xác nhận Return redirect về cùng hostname và payment/booking/ticket trên **database local** chỉ được cập nhật khi chữ ký và kết quả giao dịch hợp lệ. Nếu đã đăng ký IPN, xác nhận callback đến sau không phát vé trùng.

Không chạy migration hoặc ghi dữ liệu lên Supabase production. Build/test local chỉ xác minh code; không thay thế bài kiểm tra browser qua hostname Quick Tunnel thực tế.
