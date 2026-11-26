package com.bookworm;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Boots the whole application against a real PostgreSQL (embedded) created from the exact production DDL
 * ({@code schema.sql}), with {@code spring.jpa.hibernate.ddl-auto=validate} - so every entity mapping is checked
 * against the real schema.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
abstract class AbstractIntegrationTest {

    static final EmbeddedPostgres POSTGRES;

    static {
        try {
            POSTGRES = EmbeddedPostgres.builder().start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    POSTGRES.close();
                } catch (Exception ignored) {
                    // best effort on JVM exit
                }
            }));
            try (Connection connection = POSTGRES.getPostgresDatabase().getConnection();
                 Statement statement = connection.createStatement()) {
                statement.execute(resource("/schema.sql"));
                statement.execute(resource("/seed.sql"));
            }
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "test-only");
        registry.add("bookworm.security.jwt-secret", () -> "test-only-secret-test-only-secret-0123456789");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected MutableClock clock;

    @BeforeEach
    void resetClock() {
        clock.set(Instant.now());
    }

    protected record Session(int userId, String token) {
        String bearer() {
            return "Bearer " + token;
        }
    }

    protected Session register() throws Exception {
        String body = """
                {"firstName":"Asha","lastName":"Rao","email":"u%s@example.com","password":"correct-horse-battery"}
                """.formatted(UUID.randomUUID());
        DocumentContext ctx = read(mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        return new Session(ctx.read("$.user.id", Integer.class), ctx.read("$.accessToken", String.class));
    }

    protected Session guest() throws Exception {
        DocumentContext ctx = read(mvc.perform(post("/api/auth/guest")).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString());
        return new Session(ctx.read("$.user.id", Integer.class), ctx.read("$.accessToken", String.class));
    }

    protected int createAddress(Session session) throws Exception {
        String body = """
                {"firstName":"Asha","lastName":"Rao","addressLine":"12 MG Road","city":"Bengaluru",
                 "state":"Karnataka","pin":"560001","phone":"9876543210"}
                """;
        return read(mvc.perform(post("/api/users/me/addresses").header("Authorization", session.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString()).read("$.id", Integer.class);
    }

    protected void addToCart(Session session, int bookId, int quantity) throws Exception {
        mvc.perform(post("/api/cart/items").header("Authorization", session.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":%d,\"quantity\":%d}".formatted(bookId, quantity)))
                .andExpect(status().isCreated());
    }

    /** Creates an order from the current cart and returns the response JSON. */
    protected DocumentContext createOrder(Session session, int addressId, String coupon, int points)
            throws Exception {
        String couponJson = coupon == null ? "null" : "\"" + coupon + "\"";
        String body = "{\"addressId\":%d,\"couponCode\":%s,\"giftPointsToRedeem\":%d}"
                .formatted(addressId, couponJson, points);
        return read(mvc.perform(post("/api/orders").header("Authorization", session.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    protected DocumentContext getJson(String url, Session session) throws Exception {
        var request = get(url);
        if (session != null) {
            request.header("Authorization", session.bearer());
        }
        return read(mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    protected void setGiftPoints(Session session, int points) {
        jdbc.update("update users set gift_points = ? where id = ?", points, session.userId());
    }

    protected int giftPoints(Session session) {
        return jdbc.queryForObject("select gift_points from users where id = ?", Integer.class, session.userId());
    }

    protected static BigDecimal money(DocumentContext ctx, String path) {
        return new BigDecimal(String.valueOf(ctx.read(path, Object.class)));
    }

    protected static DocumentContext read(String json) {
        return JsonPath.parse(json);
    }

    private static String resource(String name) throws Exception {
        try (var in = AbstractIntegrationTest.class.getResourceAsStream(name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
