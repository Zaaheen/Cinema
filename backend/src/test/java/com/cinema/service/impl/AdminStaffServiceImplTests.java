package com.cinema.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cinema.dto.admin.staff.AdminStaffCreateRequest;
import com.cinema.dto.admin.staff.AdminAccountRoleRequest;
import com.cinema.entity.Role;
import com.cinema.entity.User;
import com.cinema.entity.UserStatus;
import com.cinema.exception.BusinessException;
import com.cinema.repository.RefreshTokenRepository;
import com.cinema.repository.MemberRepository;
import com.cinema.repository.RoleRepository;
import com.cinema.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

class AdminStaffServiceImplTests {

    private final UserRepository users = mock(UserRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);
    private final MemberRepository members = mock(MemberRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final AdminStaffServiceImpl service = new AdminStaffServiceImpl(users, roles, refreshTokens, members, passwordEncoder);

    @Test
    void createAlwaysAssignsEmployeeRoleAndStoresEncodedPassword() {
        Role employeeRole = new Role();
        employeeRole.setCode("EMPLOYEE");
        when(roles.findByCode("EMPLOYEE")).thenReturn(Optional.of(employeeRole));
        when(passwordEncoder.encode("secret123")).thenReturn("bcrypt-hash");
        when(users.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId(8L);
            return saved;
        });

        var response = service.create(new AdminStaffCreateRequest("cashier01", "secret123", "Cashier One", "", ""));

        assertEquals(8L, response.id());
        assertEquals("cashier01", response.username());
        assertEquals("ACTIVE", response.status());
        org.mockito.ArgumentCaptor<User> userCaptor = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(userCaptor.capture());
        assertEquals("EMPLOYEE", userCaptor.getValue().getRole().getCode());
        assertEquals("bcrypt-hash", userCaptor.getValue().getPasswordHash());
        assertNull(userCaptor.getValue().getEmail());
    }

    @Test
    void lockOnlyTargetsEmployeeAndRevokesItsRefreshTokens() {
        User employee = new User();
        employee.setId(9L);
        employee.setStatus(UserStatus.ACTIVE);
        when(users.findByIdAndRole_Code(9L, "EMPLOYEE")).thenReturn(Optional.of(employee));

        service.lock(9L);

        assertEquals(UserStatus.LOCKED, employee.getStatus());
        verify(refreshTokens).revokeAllByUserId(9L);
    }

    @Test
    void nonEmployeeCannotBeReadOrModifiedThroughStaffEndpoints() {
        when(users.findByIdAndRole_Code(10L, "EMPLOYEE")).thenReturn(Optional.empty());

        BusinessException error = assertThrows(BusinessException.class, () -> service.get(10L));

        assertEquals("Không tìm thấy nhân viên", error.getMessage());
        verify(refreshTokens, never()).revokeAllByUserId(10L);
    }

    @Test
    void deleteRemovesEmployeeWithoutMemberProfile() {
        User employee = new User();
        when(users.findByIdAndRole_Code(12L, "EMPLOYEE")).thenReturn(Optional.of(employee));

        service.delete(12L);

        verify(users).delete(employee);
        verify(users).flush();
    }

    @Test
    void deletePreservesAccountWithMemberProfile() {
        when(users.findByIdAndRole_Code(12L, "EMPLOYEE")).thenReturn(Optional.of(new User()));
        when(members.existsByUserId(12L)).thenReturn(true);

        assertThrows(BusinessException.class, () -> service.delete(12L));
        verify(users, never()).delete(any(User.class));
    }

    @Test
    void adminCannotChangeOwnRole() {
        User admin = new User();
        admin.setId(14L);
        admin.setUsername("admin");
        admin.setStatus(UserStatus.ACTIVE);
        Role role = new Role();
        role.setCode("ADMIN");
        admin.setRole(role);
        when(users.findByIdForUpdate(14L)).thenReturn(Optional.of(admin));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.changeRole("admin", 14L, new AdminAccountRoleRequest("EMPLOYEE")));

        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        assertEquals("ADMIN", admin.getRole().getCode());
        verify(refreshTokens, never()).revokeAllByUserId(14L);
        verify(users, never()).flush();
    }

    @Test
    void changeRoleKeepsAccountAndRevokesRefreshTokens() {
        User user = new User();
        user.setId(15L);
        user.setUsername("member15");
        user.setStatus(UserStatus.ACTIVE);
        Role member = new Role();
        member.setCode("MEMBER");
        user.setRole(member);
        Role employee = new Role();
        employee.setCode("EMPLOYEE");
        when(users.findByIdForUpdate(15L)).thenReturn(Optional.of(user));
        when(roles.findByCode("EMPLOYEE")).thenReturn(Optional.of(employee));

        var result = service.changeRole("admin", 15L, new AdminAccountRoleRequest("EMPLOYEE"));

        assertEquals("EMPLOYEE", result.role());
        assertEquals(15L, result.id());
        verify(refreshTokens).revokeAllByUserId(15L);
        verify(members, never()).delete(any());
    }
}
