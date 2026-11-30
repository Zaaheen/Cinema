package com.cinema;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cinema.entity.Movie;
import com.cinema.entity.Role;
import com.cinema.entity.User;
import com.cinema.entity.UserStatus;
import com.cinema.repository.MovieRepository;
import com.cinema.repository.RoleRepository;
import com.cinema.repository.UserRepository;
import com.cinema.security.JwtService;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AdminRoomApiTests {
    @Autowired private WebApplicationContext context;
    @Autowired private FilterChainProxy springSecurityFilterChain;
    @Autowired private RoleRepository roles;
    @Autowired private UserRepository users;
    @Autowired private MovieRepository movies;
    @Autowired private JwtService jwtService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(springSecurityFilterChain).build();
    }

    @Test
    void adminCanCreateRoomAndConfigureStandardVipAndUnavailableSeats() throws Exception {
        String admin = bearer("ADMIN");
        long roomId = createRoom(admin);
        String first = mvc.perform(post("/api/v1/admin/rooms/{roomId}/seats", roomId)
                        .header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(seat("a", 1, "STANDARD", "AVAILABLE")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.rowLabel").value("A"))
                .andReturn().getResponse().getContentAsString();
        long seatId = id(first);
        mvc.perform(post("/api/v1/admin/rooms/{roomId}/seats", roomId)
                        .header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(seat("A", 2, "STANDARD", "UNAVAILABLE")))
                .andExpect(status().isCreated());
        mvc.perform(put("/api/v1/admin/rooms/{roomId}/seats/{seatId}", roomId, seatId)
                        .header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(seat("B", 1, "VIP", "AVAILABLE")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.seatType").value("VIP"));
        mvc.perform(get("/api/v1/admin/rooms/{roomId}", roomId).header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.layoutLocked").value(false))
                .andExpect(jsonPath("$.data.seats.length()").value(2))
                .andExpect(jsonPath("$.data.seats[0].status").value("UNAVAILABLE"));
        mvc.perform(put("/api/v1/admin/rooms/{roomId}", roomId).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Updated room\",\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("INACTIVE"));
    }

    @Test
    void roomAndSeatMutationsRequireAdminAndValidateInput() throws Exception {
        String admin = bearer("ADMIN");
        long roomId = createRoom(admin);
        mvc.perform(post("/api/v1/admin/rooms").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Other\",\"status\":\"ACTIVE\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/admin/rooms/{roomId}/seats", roomId)
                        .header("Authorization", bearer("MEMBER")).contentType(MediaType.APPLICATION_JSON)
                        .content(seat("A", 1, "STANDARD", "AVAILABLE")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/admin/rooms/{roomId}/seats", roomId)
                        .header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(seat("A", 1, "COUPLE", "AVAILABLE")))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/admin/rooms/{roomId}/seats/{seatId}", roomId, 999999)
                        .header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(seat("A", 1, "STANDARD", "AVAILABLE")))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/admin/rooms/{roomId}/seats", roomId)
                        .header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(seat("A", 1, "STANDARD", "AVAILABLE")))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/admin/rooms/{roomId}/seats", roomId)
                        .header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(seat("a", 1, "VIP", "AVAILABLE")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("SEAT_POSITION_CONFLICT"));
    }

    @Test
    void scheduledRoomLocksLayoutAndUnavailableSeatIsNotForSale() throws Exception {
        String admin = bearer("ADMIN");
        long roomId = createRoom(admin);
        mvc.perform(post("/api/v1/admin/rooms/{roomId}/seats", roomId).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(seat("A", 1, "STANDARD", "UNAVAILABLE")))
                .andExpect(status().isCreated());
        Movie movie = new Movie();
        movie.setTitle("Room test " + UUID.randomUUID());
        movie.setGenre("Drama");
        movie.setDurationMinutes(90);
        movie.setVersion("2D");
        movie.setStatus("NOW_SHOWING");
        movie = movies.saveAndFlush(movie);
        String date = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(2) + "T10:00:00+07:00";
        String showtime = mvc.perform(post("/api/v1/admin/showtimes").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"movieId\":" + movie.getId() + ",\"roomId\":" + roomId + ",\"startsAt\":\"" + date + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/v1/admin/rooms/{roomId}", roomId).header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.layoutLocked").value(true));
        mvc.perform(put("/api/v1/admin/rooms/{roomId}", roomId).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Unsafe rename\",\"status\":\"INACTIVE\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("ROOM_LAYOUT_LOCKED"));
        mvc.perform(post("/api/v1/admin/rooms/{roomId}/seats", roomId).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(seat("A", 2, "VIP", "AVAILABLE")))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/v1/showtimes/{showtimeId}/seat-map", id(showtime)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.seats[0].availability").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.data.seats[0].unitPrice").isEmpty());
    }

    private long createRoom(String admin) throws Exception {
        String response = mvc.perform(post("/api/v1/admin/rooms").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Room " + UUID.randomUUID() + "\",\"status\":\"ACTIVE\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(response);
    }

    private String seat(String row, int number, String type, String status) {
        return "{\"rowLabel\":\"" + row + "\",\"seatNumber\":" + number + ",\"seatType\":\"" + type
                + "\",\"status\":\"" + status + "\"}";
    }

    private long id(String response) {
        return Long.parseLong(response.replaceFirst("(?s).*\\\"id\\\":(\\d+).*", "$1"));
    }

    private String bearer(String roleCode) {
        Role role = roles.findByCode(roleCode).orElseGet(() -> {
            Role value = new Role(); value.setCode(roleCode); value.setName(roleCode); return roles.saveAndFlush(value);
        });
        User user = new User(); user.setUsername("room-" + UUID.randomUUID()); user.setPasswordHash("hash");
        user.setFullName("Room Admin"); user.setStatus(UserStatus.ACTIVE); user.setRole(role);
        return "Bearer " + jwtService.generateAccessToken(users.saveAndFlush(user));
    }
}
