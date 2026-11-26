package com.bookworm.controller;

import static com.bookworm.controller.ControllerTestSupport.authenticateAs;
import static com.bookworm.controller.ControllerTestSupport.clearAuthentication;
import static com.bookworm.controller.ControllerTestSupport.mvc;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.dto.OrderDto.CreateOrderRequest;
import com.bookworm.dto.OrderDto.OrderResponse;
import com.bookworm.dto.PageResponse;
import com.bookworm.dto.PaymentDto.PaymentRequest;
import com.bookworm.dto.PaymentDto.PaymentResponse;
import com.bookworm.entity.OrderStatus;
import com.bookworm.entity.PaymentMethod;
import com.bookworm.entity.PaymentStatus;
import com.bookworm.exception.ApiException;
import com.bookworm.security.CurrentUser;
import com.bookworm.service.OrderService;
import com.bookworm.service.PaymentService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@ExtendWith(MockitoExtension.class)
class OrderControllerTest {

    private static final int USER_ID = 1;
    private static final LocalDateTime PLACED = LocalDateTime.of(2026, 1, 10, 10, 0);

    @Mock
    private OrderService orders;
    @Mock
    private PaymentService payments;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvc(new OrderController(orders, payments, new CurrentUser()));
        authenticateAs(USER_ID, "REGISTERED");
    }

    @AfterEach
    void tearDown() {
        clearAuthentication();
    }

    private static OrderResponse order(OrderStatus status) {
        return new OrderResponse(50, status, List.of(), new BigDecimal("100.00"), new BigDecimal("5.00"),
                new BigDecimal("40.00"), BigDecimal.ZERO, null, null, null, null, new BigDecimal("145.00"), null,
                null, PLACED, PLACED.plusHours(48), status == OrderStatus.CONFIRMED);
    }

    @Test
    @DisplayName("POST /api/orders: 201 with the created CONFIRMED order")
    void createOrder() throws Exception {
        when(orders.create(eq(USER_ID), any(CreateOrderRequest.class))).thenReturn(order(OrderStatus.CONFIRMED));

        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":3,\"couponCode\":\"WELCOME10\",\"giftPointsToRedeem\":5}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(50))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.totalAmount").value(145.00))
                .andExpect(jsonPath("$.cancellable").value(true));

        ArgumentCaptor<CreateOrderRequest> request = ArgumentCaptor.forClass(CreateOrderRequest.class);
        verify(orders).create(eq(USER_ID), request.capture());
        org.assertj.core.api.Assertions.assertThat(request.getValue().addressId()).isEqualTo(3);
        org.assertj.core.api.Assertions.assertThat(request.getValue().couponCode()).isEqualTo("WELCOME10");
        org.assertj.core.api.Assertions.assertThat(request.getValue().giftPointsToRedeem()).isEqualTo(5);
    }

    @Test
    @DisplayName("POST /api/orders: an empty cart gives 422 EMPTY_CART")
    void createOrderWithEmptyCart() throws Exception {
        when(orders.create(eq(USER_ID), any(CreateOrderRequest.class)))
                .thenThrow(ApiException.unprocessable("EMPTY_CART", "Your cart is empty"));

        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":3}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("EMPTY_CART"))
                .andExpect(jsonPath("$.message").value("Your cart is empty"));
    }

    @Test
    @DisplayName("POST /api/orders: a missing addressId gives 400 and the service is never called")
    void createOrderWithoutAddress() throws Exception {
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("addressId"));

        verifyNoInteractions(orders);
    }

    @Test
    @DisplayName("POST /api/orders: negative gift points give 400")
    void createOrderWithNegativeGiftPoints() throws Exception {
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":3,\"giftPointsToRedeem\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("giftPointsToRedeem"));

        verifyNoInteractions(orders);
    }

    @Test
    @DisplayName("POST /api/orders: guests are forbidden (403) and cannot check out")
    void guestsCannotCheckOut() throws Exception {
        authenticateAs(USER_ID, "GUEST");

        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":3}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verifyNoInteractions(orders);
    }

    @Test
    @DisplayName("POST /api/orders: without a token the response is 401")
    void unauthenticatedCannotCheckOut() throws Exception {
        clearAuthentication();

        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":3}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(orders);
    }

    @Test
    @DisplayName("GET /api/orders: lists the user's orders and passes the status filter and paging")
    void listOrders() throws Exception {
        when(orders.list(USER_ID, OrderStatus.SHIPPED, 1, 5))
                .thenReturn(new PageResponse<>(List.of(order(OrderStatus.SHIPPED)), 1, 5, 6, 2));

        mvc.perform(get("/api/orders").param("status", "SHIPPED").param("page", "1").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("SHIPPED"))
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    @DisplayName("GET /api/orders/{id}: another user's order gives 404")
    void getForeignOrder() throws Exception {
        when(orders.get(USER_ID, 50)).thenThrow(ApiException.notFound("Order not found"));

        mvc.perform(get("/api/orders/50"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("POST /api/orders/{id}/cancel: returns the CANCELLED order")
    void cancelOrder() throws Exception {
        when(orders.cancel(USER_ID, 50)).thenReturn(order(OrderStatus.CANCELLED));

        mvc.perform(post("/api/orders/50/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellable").value(false));
    }

    @Test
    @DisplayName("POST /api/orders/{id}/cancel: outside the cancellation window gives 409")
    void cancelTooLate() throws Exception {
        when(orders.cancel(USER_ID, 50))
                .thenThrow(ApiException.conflict("CANCELLATION_WINDOW_EXPIRED", "too late"));

        mvc.perform(post("/api/orders/50/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANCELLATION_WINDOW_EXPIRED"));
    }

    @Test
    @DisplayName("POST /api/orders/{id}/payments: 201 with the payment result")
    void payForOrder() throws Exception {
        when(payments.pay(eq(USER_ID), eq(50), any(PaymentRequest.class))).thenReturn(new PaymentResponse(70, 50,
                PaymentMethod.UPI, new BigDecimal("145.00"), PaymentStatus.SUCCESS, "TXN-1", PLACED,
                OrderStatus.CONFIRMED));

        mvc.perform(post("/api/orders/50/payments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"UPI\",\"upiId\":\"asha@okbank\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.transactionRef").value("TXN-1"));
    }

    @Test
    @DisplayName("POST /api/orders/{id}/payments: a missing method or malformed UPI id gives 400")
    void payWithInvalidBody() throws Exception {
        mvc.perform(post("/api/orders/50/payments").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("method"));
        mvc.perform(post("/api/orders/50/payments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"UPI\",\"upiId\":\"no-at-sign\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("upiId"));

        verifyNoInteractions(payments);
    }

    @Test
    @DisplayName("POST /api/orders/{id}/payments: paying twice gives 409 ALREADY_PAID")
    void payTwice() throws Exception {
        when(payments.pay(eq(USER_ID), eq(50), any(PaymentRequest.class)))
                .thenThrow(ApiException.conflict("ALREADY_PAID", "This order has already been paid"));

        mvc.perform(post("/api/orders/50/payments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"WALLET\",\"walletProvider\":\"Paytm\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_PAID"));
    }
}
