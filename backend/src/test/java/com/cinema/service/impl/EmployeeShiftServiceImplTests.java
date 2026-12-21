package com.cinema.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cinema.dto.admin.staff.AdminShiftCreateRequest;
import com.cinema.dto.admin.staff.AdminShiftUpdateRequest;
import com.cinema.entity.EmployeeShift;
import com.cinema.entity.Role;
import com.cinema.entity.ShiftType;
import com.cinema.entity.User;
import com.cinema.entity.UserStatus;
import com.cinema.exception.BusinessException;
import com.cinema.repository.EmployeeShiftRepository;
import com.cinema.repository.UserRepository;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;

class EmployeeShiftServiceImplTests {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final EmployeeShiftRepository shifts = mock(EmployeeShiftRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final Clock fixedClock = Clock.fixed(Instant.parse("2026-12-20T01:30:00Z"), ZONE);
    private final EmployeeShiftServiceImpl service = new EmployeeShiftServiceImpl(shifts, users, fixedClock);

    @Test
    void springCanConstructShiftService() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(EmployeeShiftRepository.class, () -> shifts);
            context.registerBean(UserRepository.class, () -> users);
            context.register(EmployeeShiftServiceImpl.class);
            context.refresh();
            assertNotNull(context.getBean(EmployeeShiftServiceImpl.class));
        }
    }

    @Test
    void assignShiftUsesDefaultShiftWindowAndCalculatesScheduledMinutes() {
        User employee = activeEmployee(2L, "staff_an", "Nguyễn Văn An");
        User admin = activeAdmin(1L, "admin");
        when(users.findByIdAndRole_Code(2L, "EMPLOYEE")).thenReturn(Optional.of(employee));
        when(users.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(shifts.existsByEmployeeIdAndWorkDateAndShiftType(2L, LocalDate.of(2026, 12, 21), ShiftType.MORNING))
                .thenReturn(false);
        when(shifts.saveAndFlush(any(EmployeeShift.class))).thenAnswer(inv -> {
            EmployeeShift s = inv.getArgument(0);
            s.setId(10L);
            return s;
        });

        var result = service.assignShift("admin",
                new AdminShiftCreateRequest(2L, LocalDate.of(2026, 12, 21), ShiftType.MORNING, null, null, "Quầy 1"));

        assertEquals(10L, result.id());
        assertEquals(LocalTime.of(8, 0), result.startTime());
        assertEquals(LocalTime.of(13, 0), result.endTime());
        assertEquals(300L, result.scheduledMinutes());
        assertEquals("NOT_STARTED", result.attendanceStatus());
    }

    @Test
    void assignShiftAllowsEveningShiftEndingAt23() {
        User employee = activeEmployee(2L, "staff_an", "Nguyễn Văn An");
        User admin = activeAdmin(1L, "admin");
        when(users.findByIdAndRole_Code(2L, "EMPLOYEE")).thenReturn(Optional.of(employee));
        when(users.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(shifts.existsByEmployeeIdAndWorkDateAndShiftType(2L, LocalDate.of(2026, 12, 21), ShiftType.EVENING))
                .thenReturn(false);
        when(shifts.saveAndFlush(any(EmployeeShift.class))).thenAnswer(inv -> {
            EmployeeShift s = inv.getArgument(0);
            s.setId(11L);
            return s;
        });

        var result = service.assignShift("admin",
                new AdminShiftCreateRequest(
                        2L, LocalDate.of(2026, 12, 21), ShiftType.EVENING,
                        LocalTime.of(18, 0), LocalTime.of(23, 0), null));

        assertEquals(LocalTime.of(18, 0), result.startTime());
        assertEquals(LocalTime.of(23, 0), result.endTime());
        assertEquals(300L, result.scheduledMinutes());
    }

    @Test
    void assignShiftMapsDuplicateConstraintToConflict() {
        User employee = activeEmployee(2L, "staff_an", "Nguyễn Văn An");
        when(users.findByIdAndRole_Code(2L, "EMPLOYEE")).thenReturn(Optional.of(employee));
        when(shifts.existsByEmployeeIdAndWorkDateAndShiftType(2L, LocalDate.of(2026, 12, 21), ShiftType.EVENING))
                .thenReturn(false);
        ConstraintViolationException constraint = new ConstraintViolationException(
                "duplicate slot", new SQLException("duplicate slot"), "uq_employee_shift_slot");
        when(shifts.saveAndFlush(any(EmployeeShift.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate slot", constraint));

        BusinessException error = assertThrows(BusinessException.class, () -> service.assignShift("admin",
                new AdminShiftCreateRequest(2L, LocalDate.of(2026, 12, 21), ShiftType.EVENING, null, null, null)));

        assertEquals(409, error.getStatus().value());
        assertEquals("Nhân viên đã được phân ca này trong ngày", error.getMessage());
    }

    @Test
    void assignShiftRejectsDuplicateEmployeeDateAndShiftType() {
        User employee = activeEmployee(2L, "staff_an", "Nguyễn Văn An");
        when(users.findByIdAndRole_Code(2L, "EMPLOYEE")).thenReturn(Optional.of(employee));
        when(shifts.existsByEmployeeIdAndWorkDateAndShiftType(2L, LocalDate.of(2026, 12, 21), ShiftType.EVENING))
                .thenReturn(true);

        BusinessException error = assertThrows(BusinessException.class, () -> service.assignShift("admin",
                new AdminShiftCreateRequest(2L, LocalDate.of(2026, 12, 21), ShiftType.EVENING, null, null, null)));

        assertEquals(409, error.getStatus().value());
        verify(shifts, never()).saveAndFlush(any());
    }

    @Test
    void deleteShiftRejectsWhenAlreadyCheckedIn() {
        EmployeeShift shift = new EmployeeShift();
        shift.setId(5L);
        shift.setCheckInAt(Instant.parse("2026-12-20T01:05:00Z"));
        when(shifts.findById(5L)).thenReturn(Optional.of(shift));

        BusinessException error = assertThrows(BusinessException.class, () -> service.deleteShift(5L));

        assertEquals(409, error.getStatus().value());
        verify(shifts, never()).delete(any());
    }

    @Test
    void updateShiftRejectsSlotChangeAfterCheckIn() {
        User employee = activeEmployee(2L, "staff_an", "Nguyễn Văn An");
        EmployeeShift shift = new EmployeeShift();
        shift.setId(6L);
        shift.setEmployee(employee);
        shift.setWorkDate(LocalDate.of(2026, 12, 20));
        shift.setShiftType(ShiftType.MORNING);
        shift.setStartTime(LocalTime.of(8, 0));
        shift.setEndTime(LocalTime.of(13, 0));
        shift.setCheckInAt(Instant.parse("2026-12-20T01:05:00Z"));
        when(shifts.findById(6L)).thenReturn(Optional.of(shift));

        BusinessException error = assertThrows(BusinessException.class, () -> service.updateShift(
                6L,
                new AdminShiftUpdateRequest(LocalDate.of(2026, 12, 20), ShiftType.AFTERNOON, null, null, null)));

        assertEquals(409, error.getStatus().value());
    }

    @Test
    void checkInAndCheckOutCalculateWorkedMinutes() {
        User employee = activeEmployee(2L, "staff_an", "Nguyễn Văn An");
        EmployeeShift shift = new EmployeeShift();
        shift.setId(12L);
        shift.setEmployee(employee);
        shift.setWorkDate(LocalDate.of(2026, 12, 20));
        shift.setShiftType(ShiftType.MORNING);
        shift.setStartTime(LocalTime.of(8, 0));
        shift.setEndTime(LocalTime.of(13, 0));

        when(users.findByUsername("staff_an")).thenReturn(Optional.of(employee));
        when(shifts.findByIdAndEmployeeId(12L, 2L)).thenReturn(Optional.of(shift));
        when(shifts.saveAndFlush(any(EmployeeShift.class))).thenAnswer(inv -> inv.getArgument(0));

        var checkedIn = service.checkIn("staff_an", 12L);
        assertEquals("CHECKED_IN", checkedIn.attendanceStatus());
        assertNotNull(checkedIn.checkInAt());

        Clock laterClock = Clock.fixed(Instant.parse("2026-12-20T06:00:00Z"), ZONE);
        EmployeeShiftServiceImpl laterService = new EmployeeShiftServiceImpl(shifts, users, laterClock);
        var checkedOut = laterService.checkOut("staff_an", 12L);

        assertEquals("CHECKED_OUT", checkedOut.attendanceStatus());
        assertEquals(270L, checkedOut.workedMinutes());
    }

    @Test
    void checkInRejectsWrongDateAndCheckOutRejectsWithoutCheckIn() {
        User employee = activeEmployee(2L, "staff_an", "Nguyễn Văn An");
        EmployeeShift tomorrowShift = new EmployeeShift();
        tomorrowShift.setId(15L);
        tomorrowShift.setEmployee(employee);
        tomorrowShift.setWorkDate(LocalDate.of(2026, 12, 21));
        tomorrowShift.setShiftType(ShiftType.MORNING);
        tomorrowShift.setStartTime(LocalTime.of(8, 0));
        tomorrowShift.setEndTime(LocalTime.of(13, 0));

        when(users.findByUsername("staff_an")).thenReturn(Optional.of(employee));
        when(shifts.findByIdAndEmployeeId(15L, 2L)).thenReturn(Optional.of(tomorrowShift));

        BusinessException wrongDay = assertThrows(BusinessException.class, () -> service.checkIn("staff_an", 15L));
        assertEquals(409, wrongDay.getStatus().value());

        BusinessException notCheckedIn = assertThrows(BusinessException.class, () -> service.checkOut("staff_an", 15L));
        assertEquals(409, notCheckedIn.getStatus().value());
    }

    @Test
    void getAdminScheduleAggregatesEmployeeHours() {
        User employee = activeEmployee(2L, "staff_an", "Nguyễn Văn An");
        EmployeeShift s1 = new EmployeeShift();
        s1.setId(1L);
        s1.setEmployee(employee);
        s1.setWorkDate(LocalDate.of(2026, 12, 21));
        s1.setShiftType(ShiftType.MORNING);
        s1.setStartTime(LocalTime.of(8, 0));
        s1.setEndTime(LocalTime.of(13, 0));
        s1.setCheckInAt(Instant.parse("2026-12-21T01:00:00Z"));
        s1.setCheckOutAt(Instant.parse("2026-12-21T06:00:00Z"));

        EmployeeShift s2 = new EmployeeShift();
        s2.setId(2L);
        s2.setEmployee(employee);
        s2.setWorkDate(LocalDate.of(2026, 12, 22));
        s2.setShiftType(ShiftType.EVENING);
        s2.setStartTime(LocalTime.of(18, 0));
        s2.setEndTime(LocalTime.of(23, 0));

        when(shifts.findByWorkDateBetweenOrderByWorkDateAscStartTimeAscIdAsc(
                LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 27)))
                .thenReturn(List.of(s1, s2));

        var schedule = service.getAdminSchedule(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 27));

        assertEquals(2, schedule.shifts().size());
        assertEquals(1, schedule.employeeSummaries().size());
        var summary = schedule.employeeSummaries().get(0);
        assertEquals(600L, summary.scheduledMinutes());
        assertEquals(300L, summary.workedMinutes());
        assertEquals(1, summary.completedCount());
    }

    private User activeEmployee(Long id, String username, String fullName) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setFullName(fullName);
        u.setStatus(UserStatus.ACTIVE);
        Role role = new Role();
        role.setCode("EMPLOYEE");
        u.setRole(role);
        return u;
    }

    private User activeAdmin(Long id, String username) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setStatus(UserStatus.ACTIVE);
        Role role = new Role();
        role.setCode("ADMIN");
        u.setRole(role);
        return u;
    }
}
