package com.bookworm.controller;

import static com.bookworm.controller.ControllerTestSupport.authenticateAs;
import static com.bookworm.controller.ControllerTestSupport.clearAuthentication;
import static com.bookworm.controller.ControllerTestSupport.mvc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.dto.PaymentDto.ConfirmPaymentRequest;
import com.bookworm.dto.PaymentDto.InitiatePaymentRequest;
import com.bookworm.dto.PaymentDto.PaymentResponse;
import com.bookworm.entity.OrderPaymentStatus;
import com.bookworm.entity.PaymentMethod;
import com.bookworm.entity.PaymentStatus;
import com.bookworm.exception.ApiException;
import com.bookworm.security.CurrentUser;
import com.bookworm.service.PaymentService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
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
class PaymentControllerTest {

    private static final int USER_ID = 1;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 10, 10, 0);

    @Mock
    private PaymentService payments;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvc(new PaymentController(payments, new CurrentUser()));
        authenticateAs(USER_ID, "REGISTERED");
    }

    @AfterEach
    void tearDown() {
        clearAuthentication();
    }

    private static PaymentResponse response(PaymentStatus status, OrderPaymentStatus orderStatus, String reason) {
        return new PaymentResponse(70, 50, PaymentMethod.CARD, new BigDecimal("525.00"), "INR", "TXN-AB12CD34",
                status, NOW, orderStatus, reason);
    }

    @Test
    @DisplayName("POST /api/payments/initiate: 201 with the INITIATED payment")
    void initiate() throws Exception {
        when(payments.initiate(eq(USER_ID), any(InitiatePaymentRequest.class)))
                .thenReturn(response(PaymentStatus.INITIATED, OrderPaymentStatus.PENDING, null));

        mvc.perform(post("/api/payments/initiate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":50,\"paymentMethod\":\"CARD\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transactionId").value("TXN-AB12CD34"))
                .andExpect(jsonPath("$.status").value("INITIATED"))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.orderPaymentStatus").value("PENDING"));

        ArgumentCaptor<InitiatePaymentRequest> request = ArgumentCaptor.forClass(InitiatePaymentRequest.class);
        verify(payments).initiate(eq(USER_ID), request.capture());
        assertThat(request.getValue().orderId()).isEqualTo(50);
        assertThat(request.getValue().paymentMethod()).isEqualTo(PaymentMethod.CARD);
    }

    @Test
    @DisplayName("POST /api/payments/initiate: a missing orderId or an unknown method gives 400")
    void initiateInvalidBody() throws Exception {
        mvc.perform(post("/api/payments/initiate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"UPI\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/payments/initiate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":50,\"paymentMethod\":\"BITCOIN\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(payments);
    }

    @Test
    @DisplayName("POST /api/payments/confirm: 200 SUCCESS marks the order PAID")
    void confirmSuccess() throws Exception {
        when(payments.confirm(eq(USER_ID), any(ConfirmPaymentRequest.class)))
                .thenReturn(response(PaymentStatus.SUCCESS, OrderPaymentStatus.PAID, null));

        mvc.perform(post("/api/payments/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionId\":\"TXN-AB12CD34\",\"cardNumber\":\"4111111111111111\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.orderPaymentStatus").value("PAID"));

        ArgumentCaptor<ConfirmPaymentRequest> request = ArgumentCaptor.forClass(ConfirmPaymentRequest.class);
        verify(payments).confirm(eq(USER_ID), request.capture());
        assertThat(request.getValue().transactionId()).isEqualTo("TXN-AB12CD34");
        assertThat(request.getValue().cardNumber()).isEqualTo("4111111111111111");
    }

    @Test
    @DisplayName("POST /api/payments/confirm: a declined payment is a 200 with status FAILED and a reason")
    void confirmFailed() throws Exception {
        when(payments.confirm(eq(USER_ID), any(ConfirmPaymentRequest.class)))
                .thenReturn(response(PaymentStatus.FAILED, OrderPaymentStatus.PENDING, "Payment declined"));

        mvc.perform(post("/api/payments/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionId\":\"TXN-AB12CD34\",\"cardNumber\":\"4111111111110000\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureReason").value("Payment declined"))
                .andExpect(jsonPath("$.orderPaymentStatus").value("PENDING"));
    }

    @Test
    @DisplayName("POST /api/payments/confirm: a blank transactionId or malformed UPI id gives 400")
    void confirmInvalidBody() throws Exception {
        mvc.perform(post("/api/payments/confirm").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("transactionId"));
        mvc.perform(post("/api/payments/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionId\":\"TXN-AB12CD34\",\"upiId\":\"no-at-sign\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("upiId"));

        verifyNoInteractions(payments);
    }

    @Test
    @DisplayName("POST /api/payments/confirm: an already processed payment gives 409")
    void confirmTwice() throws Exception {
        when(payments.confirm(eq(USER_ID), any(ConfirmPaymentRequest.class)))
                .thenThrow(ApiException.conflict("PAYMENT_NOT_PENDING", "This payment has already been processed"));

        mvc.perform(post("/api/payments/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionId\":\"TXN-AB12CD34\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_NOT_PENDING"));
    }

    @Test
    @DisplayName("payments: guests are forbidden (403) and without a token the response is 401")
    void guestsAndAnonymousAreRejected() throws Exception {
        authenticateAs(USER_ID, "GUEST");
        mvc.perform(post("/api/payments/initiate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":50,\"paymentMethod\":\"COD\"}"))
                .andExpect(status().isForbidden());

        clearAuthentication();
        mvc.perform(post("/api/payments/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionId\":\"TXN-AB12CD34\"}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(payments);
    }
}
