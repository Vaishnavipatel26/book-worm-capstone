package com.bookworm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.util.UUID;
import org.junit.jupiter.api.Test;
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
 * Regression test for the "POST /api/orders returns 500 INTERNAL_ERROR" incident: a database created for the old
 * payments model (payable_amount / transaction_ref / paid_at, no orders.payment_status, old CHECK constraints)
 * must be upgraded automatically at startup by {@code db/payment-gateway-migration.sql}, and the order + payment
 * flow must then work against it with {@code ddl-auto=validate}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class LegacySchemaMigrationTest {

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
                statement.execute(resource("/legacy/schema_v1.sql"));
                statement.execute(resource("/seed.sql"));
                // Pre-existing rows written by the old application version.
                statement.execute("""
                        INSERT INTO users (id, first_name, last_name, email, password_hash)
                            VALUES (900, 'Old', 'Customer', 'old@example.com', 'x');
                        INSERT INTO orders (id, user_id, subtotal, total_amount) VALUES (900, 900, 100.00, 105.00);
                        INSERT INTO orders (id, user_id, subtotal, total_amount) VALUES (901, 900, 50.00, 52.50);
                        INSERT INTO payments (order_id, payment_method, payable_amount, status, transaction_ref)
                            VALUES (900, 'CREDIT_CARD', 105.00, 'SUCCESS', 'LEGACY-REF-1');
                        """);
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
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void existingDataIsMigratedToThePaymentGatewaySchema() {
        assertThat(jdbc.queryForObject("select payment_status from orders where id = 900", String.class))
                .isEqualTo("PAID");
        assertThat(jdbc.queryForObject("select payment_status from orders where id = 901", String.class))
                .isEqualTo("PENDING");
        assertThat(jdbc.queryForMap("select payment_method, amount, status, transaction_id, currency from payments"
                + " where order_id = 900"))
                .containsEntry("payment_method", "CARD")
                .containsEntry("status", "SUCCESS")
                .containsEntry("transaction_id", "LEGACY-REF-1")
                .containsEntry("currency", "INR");
    }

    @Test
    void orderAndPaymentFlowWorksOnTheMigratedDatabase() throws Exception {
        var auth = JsonPath.parse(mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"firstName":"Asha","lastName":"Rao","email":"u%s@example.com","password":"correct-horse-battery"}
                        """.formatted(UUID.randomUUID()))).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString());
        String bearer = "Bearer " + auth.read("$.accessToken", String.class);

        int addressId = JsonPath.parse(mvc.perform(post("/api/users/me/addresses").header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"firstName":"Asha","lastName":"Rao","addressLine":"12 MG Road","city":"Bengaluru",
                         "state":"Karnataka","pin":"560001","phone":"9876543210"}
                        """)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .read("$.id", Integer.class);

        mvc.perform(post("/api/cart/items").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                .content("{\"bookId\":2,\"quantity\":1}")).andExpect(status().isCreated());

        int orderId = JsonPath.parse(mvc.perform(post("/api/orders").header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addressId + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .read("$.id", Integer.class);

        String transactionId = JsonPath.parse(mvc.perform(post("/api/payments/initiate")
                        .header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":%d,\"paymentMethod\":\"CARD\"}".formatted(orderId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .read("$.transactionId", String.class);

        mvc.perform(post("/api/payments/confirm").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionId\":\"%s\",\"cardNumber\":\"4111111111111111\"}"
                                .formatted(transactionId)))
                .andExpect(status().isOk());

        assertThat(jdbc.queryForObject("select payment_status from orders where id = ?", String.class, orderId))
                .isEqualTo("PAID");
    }

    private static String resource(String name) throws Exception {
        try (var in = LegacySchemaMigrationTest.class.getResourceAsStream(name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
