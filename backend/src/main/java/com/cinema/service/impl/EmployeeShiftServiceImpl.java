package com.cinema.service.impl;

import com.cinema.dto.admin.staff.AdminShiftCreateRequest;
import com.cinema.dto.admin.staff.AdminShiftScheduleResponse;
import com.cinema.dto.admin.staff.AdminShiftUpdateRequest;
import com.cinema.dto.admin.staff.EmployeeHoursSummary;
import com.cinema.dto.admin.staff.EmployeeShiftResponse;
import com.cinema.entity.EmployeeShift;
import com.cinema.entity.ShiftType;
import com.cinema.entity.User;
import com.cinema.entity.UserStatus;
import com.cinema.exception.BusinessException;
import com.cinema.repository.EmployeeShiftRepository;
import com.cinema.repository.UserRepository;
import com.cinema.service.EmployeeShiftService;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@Transactional
public class EmployeeShiftServiceImpl implements EmployeeShiftService {

    private static final ZoneId CINEMA_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String EMPLOYEE_ROLE = "EMPLOYEE";

    private final EmployeeShiftRepository shifts;
    private final UserRepository users;
    private final Clock clock;

    @Autowired
    public EmployeeShiftServiceImpl(
            EmployeeShiftRepository shifts,
            UserRepository users) {
        this(shifts, users, Clock.system(CINEMA_ZONE));
    }

    EmployeeShiftServiceImpl(
            EmployeeShiftRepository shifts,
            UserRepository users,
            Clock clock) {
        this.shifts = shifts;
        this.users = users;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public AdminShiftScheduleResponse getAdminSchedule(LocalDate fromDate, LocalDate toDate) {
        DateRange range = resolveRange(fromDate, toDate);
        List<EmployeeShift> items = shifts.findByWorkDateBetweenOrderByWorkDateAscStartTimeAscIdAsc(
                range.fromDate(), range.toDate());
        return toScheduleResponse(range, items);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public EmployeeShiftResponse assignShift(String adminUsername, AdminShiftCreateRequest request) {
        User employee = users.findByIdAndRole_Code(request.employeeId(), EMPLOYEE_ROLE)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy nhân viên"));
        if (employee.getStatus() != UserStatus.ACTIVE) {
            throw BusinessException.conflict("Nhân viên đã bị khóa, không thể phân ca");
        }
        if (shifts.existsByEmployeeIdAndWorkDateAndShiftType(
                employee.getId(), request.workDate(), request.shiftType())) {
            throw BusinessException.conflict("Nhân viên đã được phân ca này trong ngày");
        }

        TimeRange timeRange = resolveTimeRange(request.shiftType(), request.startTime(), request.endTime());
        User admin = users.findByUsername(adminUsername).orElse(null);

        EmployeeShift shift = new EmployeeShift();
        shift.setEmployee(employee);
        shift.setWorkDate(request.workDate());
        shift.setShiftType(request.shiftType());
        shift.setStartTime(timeRange.start());
        shift.setEndTime(timeRange.end());
        shift.setNote(normalizeNote(request.note()));
        shift.setCreatedByUser(admin);

        try {
            return EmployeeShiftResponse.from(shifts.saveAndFlush(shift));
        } catch (DataIntegrityViolationException exception) {
            if (isConstraintViolation(exception, "uq_employee_shift_slot")) {
                throw BusinessException.conflict("Nhân viên đã được phân ca này trong ngày");
            }
            throw BusinessException.badRequest("Khoảng thời gian làm việc không hợp lệ");
        }
    }

    private boolean isConstraintViolation(Throwable exception, String constraintName) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && constraintName.equals(violation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public EmployeeShiftResponse updateShift(Long shiftId, AdminShiftUpdateRequest request) {
        EmployeeShift shift = shifts.findById(shiftId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy ca làm"));
        boolean slotChanged = !shift.getWorkDate().equals(request.workDate())
                || shift.getShiftType() != request.shiftType();
        if (slotChanged && shift.getCheckInAt() != null) {
            throw BusinessException.conflict("Ca làm đã chấm công, không thể chuyển ngày hoặc đổi ca");
        }
        if (shifts.existsByEmployeeIdAndWorkDateAndShiftTypeAndIdNot(
                shift.getEmployee().getId(), request.workDate(), request.shiftType(), shiftId)) {
            throw BusinessException.conflict("Nhân viên đã được phân ca này trong ngày");
        }

        TimeRange timeRange = resolveTimeRange(request.shiftType(), request.startTime(), request.endTime());
        shift.setWorkDate(request.workDate());
        shift.setShiftType(request.shiftType());
        shift.setStartTime(timeRange.start());
        shift.setEndTime(timeRange.end());
        shift.setNote(normalizeNote(request.note()));

        return EmployeeShiftResponse.from(shifts.saveAndFlush(shift));
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteShift(Long shiftId) {
        EmployeeShift shift = shifts.findById(shiftId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy ca làm"));
        if (shift.getCheckInAt() != null) {
            throw BusinessException.conflict("Ca làm đã có dữ liệu chấm công, không thể xóa");
        }
        shifts.delete(shift);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'ADMIN')")
    public AdminShiftScheduleResponse getMySchedule(String username, LocalDate fromDate, LocalDate toDate) {
        User currentUser = requireActiveStaff(username);
        DateRange range = resolveRange(fromDate, toDate);
        List<EmployeeShift> items = shifts.findByEmployeeIdAndWorkDateBetweenOrderByWorkDateAscStartTimeAscIdAsc(
                currentUser.getId(), range.fromDate(), range.toDate());
        return toScheduleResponse(range, items);
    }

    @Override
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'ADMIN')")
    public EmployeeShiftResponse checkIn(String username, Long shiftId) {
        User currentUser = requireActiveStaff(username);
        EmployeeShift shift = shifts.findByIdAndEmployeeId(shiftId, currentUser.getId())
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy ca làm của bạn"));

        LocalDate today = LocalDate.now(clock.withZone(CINEMA_ZONE));
        if (!today.equals(shift.getWorkDate())) {
            throw BusinessException.conflict("Chỉ được check-in đúng ngày làm việc của ca");
        }
        if (shift.getCheckInAt() != null) {
            throw BusinessException.conflict("Ca làm này đã được check-in trước đó");
        }

        shift.setCheckInAt(Instant.now(clock));
        return EmployeeShiftResponse.from(shifts.saveAndFlush(shift));
    }

    @Override
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'ADMIN')")
    public EmployeeShiftResponse checkOut(String username, Long shiftId) {
        User currentUser = requireActiveStaff(username);
        EmployeeShift shift = shifts.findByIdAndEmployeeId(shiftId, currentUser.getId())
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy ca làm của bạn"));

        if (shift.getCheckInAt() == null) {
            throw BusinessException.conflict("Bạn cần check-in trước khi check-out");
        }
        if (shift.getCheckOutAt() != null) {
            throw BusinessException.conflict("Ca làm này đã được check-out trước đó");
        }

        shift.setCheckOutAt(Instant.now(clock));
        return EmployeeShiftResponse.from(shifts.saveAndFlush(shift));
    }

    private User requireActiveStaff(String username) {
        User user = users.findByUsername(username)
                .orElseThrow(() -> BusinessException.forbidden("EMPLOYEE_NOT_FOUND"));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw BusinessException.forbidden("EMPLOYEE_ACCOUNT_NOT_ACTIVE");
        }
        return user;
    }

    private DateRange resolveRange(LocalDate fromDate, LocalDate toDate) {
        LocalDate today = LocalDate.now(clock.withZone(CINEMA_ZONE));
        LocalDate from = fromDate != null
                ? fromDate
                : today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate to = toDate != null ? toDate : from.plusDays(6);
        if (to.isBefore(from)) {
            throw BusinessException.badRequest("Ngày kết thúc phải lớn hơn hoặc bằng ngày bắt đầu");
        }
        if (ChronoUnit.DAYS.between(from, to) > 31) {
            throw BusinessException.badRequest("Khoảng thời gian xem lịch tối đa 31 ngày");
        }
        return new DateRange(from, to);
    }

    private TimeRange resolveTimeRange(ShiftType shiftType, LocalTime startTime, LocalTime endTime) {
        LocalTime start = startTime != null ? startTime : shiftType.getDefaultStart();
        LocalTime end = endTime != null ? endTime : shiftType.getDefaultEnd();
        if (!end.isAfter(start)) {
            throw BusinessException.badRequest("Giờ kết thúc phải sau giờ bắt đầu");
        }
        return new TimeRange(start, end);
    }

    private AdminShiftScheduleResponse toScheduleResponse(DateRange range, List<EmployeeShift> items) {
        List<EmployeeShiftResponse> shiftResponses = items.stream()
                .map(EmployeeShiftResponse::from)
                .toList();

        Map<Long, SummaryAccumulator> accumulators = new LinkedHashMap<>();
        for (EmployeeShiftResponse item : shiftResponses) {
            SummaryAccumulator acc = accumulators.computeIfAbsent(
                    item.employeeId(),
                    ignored -> new SummaryAccumulator(
                            item.employeeId(), item.employeeUsername(), item.employeeFullName()));
            acc.totalShifts += 1;
            acc.scheduledMinutes += item.scheduledMinutes();
            acc.workedMinutes += item.workedMinutes();
            if ("CHECKED_IN".equals(item.attendanceStatus())) {
                acc.checkedInCount += 1;
            } else if ("CHECKED_OUT".equals(item.attendanceStatus())) {
                acc.completedCount += 1;
            }
        }

        List<EmployeeHoursSummary> summaries = accumulators.values().stream()
                .map(SummaryAccumulator::toRecord)
                .sorted(Comparator.comparing(EmployeeHoursSummary::employeeFullName, String.CASE_INSENSITIVE_ORDER))
                .toList();

        return new AdminShiftScheduleResponse(range.fromDate(), range.toDate(), shiftResponses, summaries);
    }

    private String normalizeNote(String note) {
        return StringUtils.hasText(note) ? note.trim() : null;
    }

    private record DateRange(LocalDate fromDate, LocalDate toDate) {}

    private record TimeRange(LocalTime start, LocalTime end) {}

    private static final class SummaryAccumulator {
        private final Long employeeId;
        private final String username;
        private final String fullName;
        private int totalShifts;
        private long scheduledMinutes;
        private long workedMinutes;
        private int checkedInCount;
        private int completedCount;

        private SummaryAccumulator(Long employeeId, String username, String fullName) {
            this.employeeId = employeeId;
            this.username = username;
            this.fullName = fullName;
        }

        private EmployeeHoursSummary toRecord() {
            return new EmployeeHoursSummary(
                    employeeId,
                    username,
                    fullName,
                    totalShifts,
                    scheduledMinutes,
                    workedMinutes,
                    checkedInCount,
                    completedCount);
        }
    }
}
