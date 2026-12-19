package com.cinema;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cinema.entity.User;
import com.cinema.entity.Role;
import com.cinema.entity.UserStatus;
import com.cinema.repository.RoleRepository;
import com.cinema.repository.UserRepository;
import com.cinema.security.JwtService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@ActiveProfiles("test")
class AdminStaffApiTests {
    @Autowired private WebApplicationContext context;
    @Autowired private FilterChainProxy security;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private JwtService jwt;

    @Test
    void adminCanListEmployeesWithAndWithoutFilters() throws Exception {
        User admin = user("ADMIN");
        User employee = user("EMPLOYEE");
        var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        String bearer = "Bearer " + jwt.generateAccessToken(admin);
        mvc.perform(get("/api/v1/admin/staff").header("Authorization", bearer))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/staff").param("q", employee.getUsername())
                        .param("status", "ACTIVE").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].id").value(employee.getId()));
        mvc.perform(get("/api/v1/admin/staff").header("Authorization", "Bearer " + jwt.generateAccessToken(employee)))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCannotChangeOwnRoleButCanChangeAnotherAccount() throws Exception {
        User admin = user("ADMIN");
        User employee = user("EMPLOYEE");
        var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        String bearer = "Bearer " + jwt.generateAccessToken(admin);

        mvc.perform(patch("/api/v1/admin/staff/accounts/{id}/role", admin.getId())
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"EMPLOYEE\"}"))
                .andExpect(status().isConflict());
        mvc.perform(patch("/api/v1/admin/staff/accounts/{id}/role", employee.getId())
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ADMIN"));
    }

    private User user(String role) {
        User user = new User();
        user.setUsername("test" + UUID.randomUUID().toString().substring(0, 8));
        user.setFullName("Test " + role);
        user.setPasswordHash("test-hash");
        user.setStatus(UserStatus.ACTIVE);
        user.setRole(roles.findByCode(role).orElseGet(() -> {
            Role entry = new Role();
            entry.setCode(role);
            entry.setName(role);
            return roles.saveAndFlush(entry);
        }));
        return users.saveAndFlush(user);
    }
}
