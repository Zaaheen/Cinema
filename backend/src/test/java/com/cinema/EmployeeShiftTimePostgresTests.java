package com.cinema;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.cinema.entity.EmployeeShift;
import com.cinema.entity.Role;
import com.cinema.entity.ShiftType;
import com.cinema.entity.User;
import com.cinema.entity.UserStatus;
import com.cinema.repository.EmployeeShiftRepository;
import com.cinema.repository.RoleRepository;
import com.cinema.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.TimeZone;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(properties = {
        "spring.profiles.active=local",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@Testcontainers(disabledWithoutDocker = true)
class EmployeeShiftTimePostgresTests {

    static {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
    }

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("cinema_employee_shift_time_test")
            .withUsername("cinema")
            .withPassword("cinema");

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("app.jwt.secret", () -> "test-secret-key-for-employee-shift-time-0123456789abcdef");
        registry.add("app.jwt.refresh-cookie-secure", () -> false);
    }

    @Autowired private EmployeeShiftRepository shifts;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private JdbcTemplate jdbcTemplate;
    @PersistenceContext private EntityManager entityManager;

    @Test
    void persistsEveningShiftEndingAt23WithoutTimezoneShift() {
        Role employeeRole = roles.findByCode("EMPLOYEE").orElseThrow();
        User employee = new User();
        employee.setUsername("shift_time_probe");
        employee.setPasswordHash("{noop}secret");
        employee.setFullName("Shift Time Probe");
        employee.setEmail("shift_time_probe@example.test");
        employee.setPhone("0900000001");
        employee.setStatus(UserStatus.ACTIVE);
        employee.setRole(employeeRole);
        employee = users.saveAndFlush(employee);

        EmployeeShift shift = new EmployeeShift();
        shift.setEmployee(employee);
        shift.setWorkDate(LocalDate.of(2027, 1, 5));
        shift.setShiftType(ShiftType.EVENING);
        shift.setStartTime(LocalTime.of(18, 0));
        shift.setEndTime(LocalTime.of(23, 0));

        EmployeeShift saved = shifts.saveAndFlush(shift);

        assertEquals(LocalTime.of(18, 0), saved.getStartTime());
        assertEquals(LocalTime.of(23, 0), saved.getEndTime());
        assertEquals(LocalTime.of(18, 0), jdbcTemplate.queryForObject(
                "SELECT start_time FROM employee_shifts WHERE id = ?", LocalTime.class, saved.getId()));
        assertEquals(LocalTime.of(23, 0), jdbcTemplate.queryForObject(
                "SELECT end_time FROM employee_shifts WHERE id = ?", LocalTime.class, saved.getId()));

        entityManager.clear();
        EmployeeShift reloaded = shifts.findById(saved.getId()).orElseThrow();
        assertEquals(LocalTime.of(18, 0), reloaded.getStartTime());
        assertEquals(LocalTime.of(23, 0), reloaded.getEndTime());
    }
}
