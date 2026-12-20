package com.cinema.repository;

import com.cinema.entity.EmployeeShift;
import com.cinema.entity.ShiftType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmployeeShiftRepository extends JpaRepository<EmployeeShift, Long> {

    List<EmployeeShift> findByWorkDateBetweenOrderByWorkDateAscStartTimeAscIdAsc(
            LocalDate fromDate, LocalDate toDate);

    List<EmployeeShift> findByEmployeeIdAndWorkDateBetweenOrderByWorkDateAscStartTimeAscIdAsc(
            Long employeeId, LocalDate fromDate, LocalDate toDate);

    Optional<EmployeeShift> findByIdAndEmployeeId(Long id, Long employeeId);

    boolean existsByEmployeeIdAndWorkDateAndShiftType(Long employeeId, LocalDate workDate, ShiftType shiftType);

    boolean existsByEmployeeIdAndWorkDateAndShiftTypeAndIdNot(
            Long employeeId, LocalDate workDate, ShiftType shiftType, Long id);
}
