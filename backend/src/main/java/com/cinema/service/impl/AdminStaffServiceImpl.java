package com.cinema.service.impl;

import com.cinema.common.PageResponse;
import com.cinema.dto.admin.staff.AdminStaffCreateRequest;
import com.cinema.dto.admin.staff.AdminAccountRoleRequest;
import com.cinema.dto.admin.staff.AdminAccountRoleResponse;
import com.cinema.dto.admin.staff.AdminStaffResponse;
import com.cinema.dto.admin.staff.AdminStaffUpdateRequest;
import com.cinema.entity.Role;
import com.cinema.entity.Member;
import com.cinema.entity.User;
import com.cinema.entity.UserStatus;
import com.cinema.exception.BusinessException;
import com.cinema.repository.RefreshTokenRepository;
import com.cinema.repository.MemberRepository;
import com.cinema.repository.RoleRepository;
import com.cinema.repository.UserRepository;
import com.cinema.service.AdminStaffService;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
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
    private final MemberRepository members;
    private final PasswordEncoder passwordEncoder;

    public AdminStaffServiceImpl(UserRepository users, RoleRepository roles,
            RefreshTokenRepository refreshTokens, MemberRepository members, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.roles = roles;
        this.refreshTokens = refreshTokens;
        this.members = members;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminStaffResponse> list(
            String query, UserStatus status, int page, int size) {

        String normalizedQuery = StringUtils.hasText(query) ? query.trim() : null;

        Specification<User> specification = (root, criteriaQuery, builder) -> {
            var predicates = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
            predicates.add(builder.equal(root.get("role").get("code"), EMPLOYEE_ROLE));
            if (status != null) {
                predicates.add(builder.equal(root.get("status"), status));
            }
            if (normalizedQuery != null) {
                String pattern = "%" + normalizedQuery.toLowerCase(Locale.ROOT) + "%";
                predicates.add(builder.or(
                        builder.like(builder.lower(root.get("username")), pattern),
                        builder.like(builder.lower(root.get("fullName")), pattern),
                        builder.like(builder.lower(root.get("email")), pattern),
                        builder.like(root.get("phone"), pattern)));
            }
            return builder.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        var employees = users.findAll(
                specification,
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

    @Override
    public void delete(Long staffId) {
        User user = employee(staffId);
        if (members.existsByUserId(staffId)) {
            throw BusinessException.conflict("Tài khoản có hồ sơ thành viên. Hãy khóa tài khoản để giữ dữ liệu.");
        }
        try {
            // Refresh tokens are removed by the users foreign key's ON DELETE CASCADE.
            users.delete(user);
            users.flush();
        } catch (DataIntegrityViolationException exception) {
            throw BusinessException.conflict("Nhân viên đã có dữ liệu nghiệp vụ liên quan. Hãy khóa tài khoản để giữ lịch sử.");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public AdminAccountRoleResponse getAccountRole(Long userId) {
        return AdminAccountRoleResponse.from(users.findById(userId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy tài khoản")));
    }

    @Override
    public AdminAccountRoleResponse changeRole(String actorUsername, Long userId, AdminAccountRoleRequest request) {
        User user = users.findByIdForUpdate(userId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy tài khoản"));
        if (user.getUsername().equals(actorUsername)) {
            throw BusinessException.conflict("Không thể tự thay đổi vai trò tài khoản");
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw BusinessException.conflict("Tài khoản đã khóa. Hãy mở khóa trước khi đổi vai trò.");
        }
        if (!java.util.Set.of("MEMBER", "EMPLOYEE", "ADMIN").contains(request.role())) {
            throw BusinessException.badRequest("Vai trò không hợp lệ");
        }
        if (user.getRole().getCode().equals(request.role())) {
            throw BusinessException.conflict("Tài khoản đã có vai trò này");
        }
        Role role = roles.findByCode(request.role())
                .orElseThrow(() -> new IllegalStateException("Chưa seed vai trò"));
        if ("MEMBER".equals(request.role()) && !members.existsByUserId(userId)) {
            Member member = new Member();
            member.setUser(user);
            member.setMemberCode(String.format("MB%08d", userId));
            members.save(member);
        }
        user.setRole(role);
        refreshTokens.revokeAllByUserId(userId);
        users.flush();
        return AdminAccountRoleResponse.from(user);
    }

    private User employee(Long staffId) {
        return users.findByIdAndRole_Code(staffId, EMPLOYEE_ROLE)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy nhân viên"));
    }

    private String normalize(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
