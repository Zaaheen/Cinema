package com.cinema.service.impl;

import com.cinema.common.PageResponse;
import com.cinema.dto.admin.staff.AdminStaffCreateRequest;
import com.cinema.dto.admin.staff.AdminStaffResponse;
import com.cinema.dto.admin.staff.AdminStaffUpdateRequest;
import com.cinema.entity.Role;
import com.cinema.entity.User;
import com.cinema.entity.UserStatus;
import com.cinema.exception.BusinessException;
import com.cinema.repository.RefreshTokenRepository;
import com.cinema.repository.RoleRepository;
import com.cinema.repository.UserRepository;
import com.cinema.service.AdminStaffService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@Transactional
@PreAuthorize("hasRole('ADMIN')")
public class AdminStaffServiceImpl implements AdminStaffService {

    private static final String EMPLOYEE_ROLE = "EMPLOYEE";
    private final UserRepository users;
    private final RoleRepository roles;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;

    public AdminStaffServiceImpl(UserRepository users, RoleRepository roles,
            RefreshTokenRepository refreshTokens, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.roles = roles;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminStaffResponse> list(
            String query, UserStatus status, int page, int size) {

        String normalizedQuery = StringUtils.hasText(query) ? query.trim() : null;

        var employees = users.searchEmployees(
                normalizedQuery,
                status,
                PageRequest.of(
                        page,
                        size,
                        Sort.by(
                                Sort.Order.desc("createdAt"),
                                Sort.Order.desc("id")
                        )
                )
        );

        return PageResponse.from(employees.map(AdminStaffResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public AdminStaffResponse get(Long staffId) {
        return AdminStaffResponse.from(employee(staffId));
    }

    @Override
    public AdminStaffResponse create(AdminStaffCreateRequest request) {
        Role employeeRole = roles.findByCode(EMPLOYEE_ROLE)
                .orElseThrow(() -> new IllegalStateException("Chưa seed role EMPLOYEE trong database"));
        User user = new User();
        user.setUsername(request.username().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName().trim());
        user.setEmail(normalize(request.email()));
        user.setPhone(normalize(request.phone()));
        user.setStatus(UserStatus.ACTIVE);
        user.setRole(employeeRole);
        try {
            return AdminStaffResponse.from(users.saveAndFlush(user));
        } catch (DataIntegrityViolationException exception) {
            throw BusinessException.conflict("Tên đăng nhập, email hoặc số điện thoại đã được sử dụng");
        }
    }

    @Override
    public AdminStaffResponse update(Long staffId, AdminStaffUpdateRequest request) {
        User user = employee(staffId);
        String email = normalize(request.email());
        String phone = normalize(request.phone());
        if (email != null && users.existsByEmailAndIdNot(email, staffId)) {
            throw BusinessException.conflict("Email đã được sử dụng");
        }
        if (phone != null && users.existsByPhoneAndIdNot(phone, staffId)) {
            throw BusinessException.conflict("Số điện thoại đã được sử dụng");
        }
        user.setFullName(request.fullName().trim());
        user.setEmail(email);
        user.setPhone(phone);
        UserStatus nextStatus = UserStatus.valueOf(request.status());
        if (nextStatus == UserStatus.LOCKED && user.getStatus() != UserStatus.LOCKED) {
            refreshTokens.revokeAllByUserId(staffId);
        }
        user.setStatus(nextStatus);
        try {
            return AdminStaffResponse.from(users.saveAndFlush(user));
        } catch (DataIntegrityViolationException exception) {
            throw BusinessException.conflict("Email hoặc số điện thoại đã được sử dụng");
        }
    }

    @Override
    public void lock(Long staffId) {
        User user = employee(staffId);
        user.setStatus(UserStatus.LOCKED);
        refreshTokens.revokeAllByUserId(staffId);
    }

    private User employee(Long staffId) {
        return users.findByIdAndRole_Code(staffId, EMPLOYEE_ROLE)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy nhân viên"));
    }

    private String normalize(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
