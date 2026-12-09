package com.cinema;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(properties = "spring.profiles.active=local")
@Testcontainers(disabledWithoutDocker = true)
class AdminRoomPostgresApiTests {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("cinema_room_test").withUsername("cinema").withPassword("cinema");

    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("app.jwt.secret", () -> "room-postgres-test-secret-only-0123456789abcdef");
    }

    @Autowired private WebApplicationContext context;
    @Autowired private FilterChainProxy filter;
    @Autowired private RoleRepository roles;
    @Autowired private UserRepository users;
    @Autowired private MovieRepository movies;
    @Autowired private JwtService jwt;
    @Autowired private Flyway flyway;

    @Test
    void freshV1ThroughV13SchemaProtectsSeatPositionsAndScheduledLayout() throws Exception {
        flyway.validate();
        assertEquals("13", flyway.info().current().getVersion().toString());
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(filter).build();
        String admin = bearer();
        String roomJson = mvc.perform(post("/api/v1/admin/rooms").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"PG room " + UUID.randomUUID() + "\",\"status\":\"ACTIVE\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long roomId = id(roomJson);
        String seatJson = mvc.perform(post("/api/v1/admin/rooms/{roomId}/seats", roomId).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rowLabel\":\"A\",\"seatNumber\":1,\"seatType\":\"STANDARD\",\"status\":\"UNAVAILABLE\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long seatId = id(seatJson);
        mvc.perform(post("/api/v1/admin/rooms/{roomId}/seats", roomId).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rowLabel\":\"a\",\"seatNumber\":1,\"seatType\":\"VIP\",\"status\":\"AVAILABLE\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("SEAT_POSITION_CONFLICT"));
        Movie movie = new Movie();
        movie.setTitle("PG movie " + UUID.randomUUID()); movie.setGenre("Drama"); movie.setDurationMinutes(90);
        movie.setVersion("2D"); movie.setStatus("NOW_SHOWING"); movie = movies.saveAndFlush(movie);
        String startsAt = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(3) + "T10:00:00+07:00";
        String showtimeJson = mvc.perform(post("/api/v1/admin/showtimes").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"movieId\":" + movie.getId() + ",\"roomId\":" + roomId + ",\"startsAt\":\"" + startsAt + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        mvc.perform(put("/api/v1/admin/rooms/{roomId}/seats/{seatId}", roomId, seatId)
                        .header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rowLabel\":\"B\",\"seatNumber\":1,\"seatType\":\"VIP\",\"status\":\"AVAILABLE\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("ROOM_LAYOUT_LOCKED"));
        mvc.perform(get("/api/v1/showtimes/{showtimeId}/seat-map", id(showtimeJson)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.seats[0].availability").value("UNAVAILABLE"));
    }

    private long id(String response) {
        return Long.parseLong(response.replaceFirst("(?s).*\\\"id\\\":(\\d+).*", "$1"));
    }

    private String bearer() {
        Role role = roles.findByCode("ADMIN").orElseThrow();
        User user = new User(); user.setUsername("pg-room-" + UUID.randomUUID()); user.setPasswordHash("hash");
        user.setFullName("Room Admin"); user.setStatus(UserStatus.ACTIVE); user.setRole(role);
        return "Bearer " + jwt.generateAccessToken(users.saveAndFlush(user));
    }
}
