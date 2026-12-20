-- V14 lưu start_time/end_time qua java.sql.Time nên bị lệch múi giờ của năm 1970
-- (Asia/Ho_Chi_Minh khi đó là UTC+8) so với hiện tại (UTC+7): giá trị ghi vào DB bị +1 giờ,
-- còn 23:00 bị cuộn thành 00:00 và vi phạm ck_employee_shifts_time.
-- EmployeeShift đã chuyển sang @JdbcTypeCode(SqlTypes.LOCAL_TIME); chuẩn hóa lại dữ liệu cũ.
UPDATE employee_shifts
SET start_time = start_time - INTERVAL '1 hour',
    end_time = end_time - INTERVAL '1 hour';
