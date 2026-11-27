package com.bookworm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.DocumentContext;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class OrderFlowTest extends AbstractIntegrationTest {

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    // ------------------------------------------------------------------ pricing

    @Test
    void createsOrderWithSubtotalTaxCouponAndGiftPoints() throws Exception {
        Session user = register();
        int address = createAddress(user);
        setGiftPoints(user, 200);
        addToCart(user, 2, 1); // 299
        addToCart(user, 1, 1); // 399

        DocumentContext order = createOrder(user, address, "welcome10", 50);

        assertThat(money(order, "$.subtotal")).isEqualByComparingTo(bd("698.00"));
        assertThat(money(order, "$.couponDiscount")).isEqualByComparingTo(bd("69.80"));
        assertThat(money(order, "$.tax")).isEqualByComparingTo(bd("31.41"));            // 5% of 628.20
        assertThat(money(order, "$.deliveryCharges")).isEqualByComparingTo(bd("0.00")); // >= 500 => free
        assertThat(money(order, "$.giftPointsDiscount")).isEqualByComparingTo(bd("50.00"));
        assertThat(money(order, "$.discountAmount")).isEqualByComparingTo(bd("119.80"));
        assertThat(money(order, "$.totalAmount")).isEqualByComparingTo(bd("609.61"));
        assertThat(order.<String>read("$.status")).isEqualTo("CONFIRMED");
        assertThat(order.<String>read("$.couponCode")).isEqualTo("WELCOME10");
        assertThat(order.<Integer>read("$.giftPointsRedeemed")).isEqualTo(50);
        assertThat(order.<Boolean>read("$.cancellable")).isTrue();

        assertThat(giftPoints(user)).isEqualTo(150);
        assertThat(getJson("/api/cart", user).<Integer>read("$.itemCount")).isZero();
        assertThat(jdbc.queryForObject("select count(*) from order_items where order_id = ?", Integer.class,
                order.<Integer>read("$.id"))).isEqualTo(2);
    }

    @Test
    void smallPhysicalOrderPaysDeliveryButEbookDoesNot() throws Exception {
        Session user = register();
        int address = createAddress(user);

        addToCart(user, 2, 1); // 299 paperback
        DocumentContext physical = createOrder(user, address, null, 0);
        assertThat(money(physical, "$.deliveryCharges")).isEqualByComparingTo(bd("40.00"));
        assertThat(money(physical, "$.tax")).isEqualByComparingTo(bd("14.95"));
        assertThat(money(physical, "$.totalAmount")).isEqualByComparingTo(bd("353.95"));

        addToCart(user, 3, 1); // 99 eBook
        DocumentContext ebook = createOrder(user, address, null, 0);
        assertThat(money(ebook, "$.deliveryCharges")).isEqualByComparingTo(bd("0.00"));
        assertThat(money(ebook, "$.totalAmount")).isEqualByComparingTo(bd("103.95"));
    }

    @Test
    void giftPointsAreCappedSoTheTotalNeverGoesNegative() throws Exception {
        Session user = register();
        int address = createAddress(user);
        setGiftPoints(user, 100000);
        addToCart(user, 3, 1); // 99 eBook => payable 103.95

        DocumentContext order = createOrder(user, address, null, 100000);

        assertThat(order.<Integer>read("$.giftPointsRedeemed")).isEqualTo(103);
        assertThat(money(order, "$.totalAmount")).isEqualByComparingTo(bd("0.95"));
        assertThat(giftPoints(user)).isEqualTo(100000 - 103);
    }

    @Test
    void rejectsBadCouponTooManyPointsEmptyCartAndForeignAddress() throws Exception {
        Session user = register();
        int address = createAddress(user);

        postOrder(user, address, "\"WELCOME10\"", 0).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("EMPTY_CART"));

        addToCart(user, 1, 1);
        postOrder(user, address, "\"NOPE\"", 0).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_COUPON"));
        postOrder(user, address, "null", 10).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_GIFT_POINTS"));

        Session other = register();
        postOrder(other, address, "null", 0).andExpect(status().isNotFound()); // someone else's address
        assertThat(jdbc.queryForObject("select count(*) from orders where user_id = ?", Integer.class,
                user.userId())).isZero();
    }

    private org.springframework.test.web.servlet.ResultActions postOrder(Session s, int address, String coupon,
                                                                         int points) throws Exception {
        return mvc.perform(post("/api/orders").header("Authorization", s.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"addressId\":%d,\"couponCode\":%s,\"giftPointsToRedeem\":%d}"
                        .formatted(address, coupon, points)));
    }

    // ------------------------------------------------------- 48 hour cancellation

    @Test
    void cancelsWithinFortyEightHoursAndRestoresGiftPoints() throws Exception {
        Session user = register();
        int address = createAddress(user);
        setGiftPoints(user, 200);
        addToCart(user, 2, 1);
        addToCart(user, 1, 1);
        int orderId = createOrder(user, address, "WELCOME10", 50).read("$.id", Integer.class);
        pay(user, orderId).andExpect(status().isOk());
        assertThat(giftPoints(user)).isEqualTo(150);

        clock.advance(Duration.ofHours(47).plusMinutes(59));
        mvc.perform(post("/api/orders/{id}/cancel", orderId).header("Authorization", user.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellable").value(false))
                .andExpect(jsonPath("$.payment.status").value("REFUNDED"))
                .andExpect(jsonPath("$.paymentStatus").value("REFUNDED"));

        assertThat(giftPoints(user)).isEqualTo(200); // 50 redeemed points are given back
        assertThat(jdbc.queryForObject("select status from payments where order_id = ?", String.class, orderId))
                .isEqualTo("REFUNDED");
    }

    @Test
    void cancellationIsAllowedExactlyAtFortyEightHours() throws Exception {
        Session user = register();
        int address = createAddress(user);
        addToCart(user, 1, 1);
        int orderId = createOrder(user, address, null, 0).read("$.id", Integer.class);
        Instant placed = jdbc.queryForObject("select created_at from orders where id = ?",
                java.sql.Timestamp.class, orderId).toLocalDateTime().toInstant(java.time.ZoneOffset.UTC);

        clock.set(placed.plus(Duration.ofHours(48)));
        mvc.perform(post("/api/orders/{id}/cancel", orderId).header("Authorization", user.bearer()))
                .andExpect(status().isOk());
    }

    @Test
    void cancellationIsRejectedAfterFortyEightHours() throws Exception {
        Session user = register();
        int address = createAddress(user);
        addToCart(user, 1, 1);
        int orderId = createOrder(user, address, null, 0).read("$.id", Integer.class);

        clock.advance(Duration.ofHours(48).plusSeconds(1));

        assertThat(getJson("/api/orders/" + orderId, user).<Boolean>read("$.cancellable")).isFalse();
        mvc.perform(post("/api/orders/{id}/cancel", orderId).header("Authorization", user.bearer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANCELLATION_WINDOW_EXPIRED"));
        assertThat(jdbc.queryForObject("select status from orders where id = ?", String.class, orderId))
                .isEqualTo("CONFIRMED");
    }

    @Test
    void shippedOrCancelledOrdersCannotBeCancelled() throws Exception {
        Session user = register();
        int address = createAddress(user);
        addToCart(user, 1, 1);
        int orderId = createOrder(user, address, null, 0).read("$.id", Integer.class);

        jdbc.update("update orders set status = 'SHIPPED' where id = ?", orderId);
        mvc.perform(post("/api/orders/{id}/cancel", orderId).header("Authorization", user.bearer()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOT_CANCELLABLE"));

        jdbc.update("update orders set status = 'CANCELLED' where id = ?", orderId);
        mvc.perform(post("/api/orders/{id}/cancel", orderId).header("Authorization", user.bearer()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_CANCELLED"));
    }

    @Test
    void usersCannotSeeOrCancelEachOthersOrders() throws Exception {
        Session owner = register();
        Session intruder = register();
        int address = createAddress(owner);
        addToCart(owner, 1, 1);
        int orderId = createOrder(owner, address, null, 0).read("$.id", Integer.class);

        mvc.perform(get("/api/orders/{id}", orderId).header("Authorization", intruder.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/orders/{id}/cancel", orderId).header("Authorization", intruder.bearer()))
                .andExpect(status().isNotFound());
        assertThat(getJson("/api/orders", intruder).<Integer>read("$.totalElements")).isZero();
    }

    // ------------------------------------------------------------------ payment

    private org.springframework.test.web.servlet.ResultActions initiate(Session s, int orderId, String method)
            throws Exception {
        return mvc.perform(post("/api/payments/initiate").header("Authorization", s.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":%d,\"paymentMethod\":\"%s\"}".formatted(orderId, method)));
    }

    private org.springframework.test.web.servlet.ResultActions confirm(Session s, String transactionId, String details)
            throws Exception {
        return mvc.perform(post("/api/payments/confirm").header("Authorization", s.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"transactionId\":\"%s\"%s}".formatted(transactionId, details)));
    }

    private String initiateTransaction(Session s, int orderId, String method) throws Exception {
        return read(initiate(s, orderId, method).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString()).read("$.transactionId", String.class);
    }

    /** Initiates and confirms a UPI payment; returns the confirm response. */
    private org.springframework.test.web.servlet.ResultActions pay(Session s, int orderId) throws Exception {
        return confirm(s, initiateTransaction(s, orderId, "UPI"), ",\"upiId\":\"reader@examplebank\"");
    }

    @Test
    void paymentIsInitiatedConfirmedAndCannotBeRepeated() throws Exception {
        Session user = register();
        int address = createAddress(user);
        addToCart(user, 2, 1);
        int orderId = createOrder(user, address, null, 0).read("$.id", Integer.class);
        assertThat(getJson("/api/orders/" + orderId, user).<String>read("$.paymentStatus")).isEqualTo("PENDING");

        initiate(user, orderId, "UPI").andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("INITIATED"))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.amount").value(353.95))
                .andExpect(jsonPath("$.transactionId").value(org.hamcrest.Matchers.matchesPattern("TXN-[0-9A-F]{8}")));
        pay(user, orderId).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.paymentMethod").value("UPI"))
                .andExpect(jsonPath("$.orderPaymentStatus").value("PAID"));

        var order = getJson("/api/orders/" + orderId, user);
        assertThat(order.<String>read("$.paymentStatus")).isEqualTo("PAID");
        assertThat(order.<String>read("$.payment.transactionId")).startsWith("TXN-");
        initiate(user, orderId, "UPI").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_PAID"));
    }

    @Test
    void cardEndingInZerosIsDeclinedAndCanBeRetried() throws Exception {
        Session user = register();
        int address = createAddress(user);
        addToCart(user, 2, 1);
        int orderId = createOrder(user, address, null, 0).read("$.id", Integer.class);

        String declined = initiateTransaction(user, orderId, "CARD");
        confirm(user, declined, ",\"cardNumber\":\"4111 1111 1111 0000\"").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.orderPaymentStatus").value("PENDING"))
                .andExpect(jsonPath("$.failureReason").isNotEmpty());
        confirm(user, declined, ",\"cardNumber\":\"4111111111111111\"").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_NOT_PENDING"));

        String retry = initiateTransaction(user, orderId, "CARD");
        assertThat(retry).isNotEqualTo(declined);
        confirm(user, retry, ",\"cardNumber\":\"4111111111111111\"").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));
        assertThat(jdbc.queryForObject("select payment_status from orders where id = ?", String.class, orderId))
                .isEqualTo("PAID");
    }

    @Test
    void paymentValidatesMethodSpecificFields() throws Exception {
        Session user = register();
        int address = createAddress(user);
        addToCart(user, 2, 1);
        int orderId = createOrder(user, address, null, 0).read("$.id", Integer.class);

        for (String body : new String[] {"{\"orderId\":%d}".formatted(orderId),
                "{\"orderId\":%d,\"paymentMethod\":\"BITCOIN\"}".formatted(orderId),
                "{\"paymentMethod\":\"UPI\"}", "{\"orderId\":%d,\"paymentMethod\":\"WALLET\"}".formatted(orderId)}) {
            mvc.perform(post("/api/payments/initiate").header("Authorization", user.bearer())
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        String card = initiateTransaction(user, orderId, "CARD");
        confirm(user, card, "").andExpect(status().isBadRequest());
        confirm(user, card, ",\"cardNumber\":\"12\"").andExpect(status().isBadRequest());
        confirm(user, card, ",\"cardNumber\":\"4111-1111-1111-1111\"").andExpect(status().isOk());
    }

    @Test
    void cashOnDeliveryAndNetBankingSucceed() throws Exception {
        Session user = register();
        int address = createAddress(user);
        addToCart(user, 2, 1);
        int cod = createOrder(user, address, null, 0).read("$.id", Integer.class);
        confirm(user, initiateTransaction(user, cod, "COD"), "").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));

        addToCart(user, 1, 1);
        int bank = createOrder(user, address, null, 0).read("$.id", Integer.class);
        String txn = initiateTransaction(user, bank, "NET_BANKING");
        confirm(user, txn, "").andExpect(status().isBadRequest());
        confirm(user, txn, ",\"bankName\":\"HDFC Bank\"").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));
    }

    @Test
    void usersCannotPayEachOthersOrders() throws Exception {
        Session owner = register();
        Session intruder = register();
        int address = createAddress(owner);
        addToCart(owner, 1, 1);
        int orderId = createOrder(owner, address, null, 0).read("$.id", Integer.class);
        String txn = initiateTransaction(owner, orderId, "COD");

        initiate(intruder, orderId, "COD").andExpect(status().isNotFound());
        confirm(intruder, txn, "").andExpect(status().isNotFound());
        confirm(owner, "TXN-UNKNOWN", "").andExpect(status().isNotFound());
    }

    @Test
    void cancelledOrdersCannotBePaid() throws Exception {
        Session user = register();
        int address = createAddress(user);
        addToCart(user, 1, 1);
        int orderId = createOrder(user, address, null, 0).read("$.id", Integer.class);
        mvc.perform(post("/api/orders/{id}/cancel", orderId).header("Authorization", user.bearer()))
                .andExpect(status().isOk());
        initiate(user, orderId, "UPI").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_CANCELLED"));
    }

    // ------------------------------------------------------------------ reorder

    @Test
    void reorderPutsPreviousItemsBackInTheCart() throws Exception {
        Session user = register();
        int address = createAddress(user);
        addToCart(user, 1, 2);
        addToCart(user, 2, 1);
        int orderId = createOrder(user, address, null, 0).read("$.id", Integer.class);

        var response = read(mvc.perform(post("/api/orders/{id}/reorder", orderId)
                        .header("Authorization", user.bearer())).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString());

        assertThat(response.<Integer>read("$.cart.itemCount")).isEqualTo(3);
        assertThat(response.<Integer>read("$.skippedItems")).isZero();
    }

    // -------------------------------------------------- guests, cart, auth rules

    @Test
    void guestsCanUseTheCartButNotCheckoutWishlistOrReviews() throws Exception {
        Session guest = guest();
        addToCart(guest, 1, 1);
        assertThat(getJson("/api/cart", guest).<Integer>read("$.itemCount")).isEqualTo(1);

        mvc.perform(get("/api/orders").header("Authorization", guest.bearer())).andExpect(status().isForbidden());
        mvc.perform(post("/api/orders").header("Authorization", guest.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":1}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/wishlist").header("Authorization", guest.bearer())).andExpect(status().isForbidden());
        mvc.perform(get("/api/users/me/addresses").header("Authorization", guest.bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/books/1/reviews").header("Authorization", guest.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rating\":5}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void cartItemsCanBeUpdatedRemovedAndAreIsolatedPerUser() throws Exception {
        Session user = register();
        Session other = register();
        addToCart(user, 1, 1);
        addToCart(user, 1, 2); // merges into one line
        var cart = getJson("/api/cart", user);
        assertThat(cart.<Integer>read("$.items.length()")).isEqualTo(1);
        assertThat(cart.<Integer>read("$.items[0].quantity")).isEqualTo(3);
        assertThat(money(cart, "$.subtotal")).isEqualByComparingTo(bd("1197.00"));
        int itemId = cart.read("$.items[0].id", Integer.class);

        mvc.perform(patch("/api/cart/items/{id}", itemId).header("Authorization", other.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":5}"))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/cart/items/{id}", itemId).header("Authorization", user.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":5}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.itemCount").value(5));
        mvc.perform(patch("/api/cart/items/{id}", itemId).header("Authorization", user.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":0}"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/cart/items/{id}", itemId).header("Authorization", user.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.itemCount").value(0));
    }

    @Test
    void wishlistAndReviewsWork() throws Exception {
        Session user = register();
        mvc.perform(post("/api/wishlist").header("Authorization", user.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":1}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/wishlist").header("Authorization", user.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":1}"))
                .andExpect(status().isConflict());
        assertThat(getJson("/api/wishlist", user).<Integer>read("$.totalElements")).isEqualTo(1);
        mvc.perform(delete("/api/wishlist/1").header("Authorization", user.bearer()))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/wishlist/1").header("Authorization", user.bearer()))
                .andExpect(status().isNotFound());

        mvc.perform(post("/api/books/2/reviews").header("Authorization", user.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rating\":4,\"comment\":\"Great\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.reviewerName").value("Asha R."));
        mvc.perform(post("/api/books/2/reviews").header("Authorization", user.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rating\":5}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/books/2/reviews").header("Authorization", register().bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rating\":6}"))
                .andExpect(status().isBadRequest());
        assertThat(getJson("/api/books/2/reviews", null).<Integer>read("$.totalElements")).isEqualTo(1);
    }

    @Test
    void protectedEndpointsRequireAValidToken() throws Exception {
        mvc.perform(get("/api/orders")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/cart").header("Authorization", "Bearer not-a-token"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/books")).andExpect(status().isOk());
    }

    @Test
    void loginRegistrationAndCorsBehave() throws Exception {
        String email = "login-" + java.util.UUID.randomUUID() + "@example.com";
        String register = "{\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\"%s\",\"password\":\"correct-horse-battery\"}"
                .formatted(email);
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(register))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(register))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(register.replace(email, "x" + email).replace("correct-horse-battery", "short")))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse-battery\"}".formatted(email)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"wrong-password-here\"}".formatted(email)))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\",\"password\":\"wrong-password-here\"}"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/books").header("Origin", "http://localhost:3000"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Access-Control-Allow-Origin", "*"));
    }
}
