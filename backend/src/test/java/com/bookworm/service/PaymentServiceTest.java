package com.bookworm.service;

import static com.bookworm.TestData.assertApiError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bookworm.TestData;
import com.bookworm.dto.PaymentDto.ConfirmPaymentRequest;
import com.bookworm.dto.PaymentDto.InitiatePaymentRequest;
import com.bookworm.dto.PaymentDto.PaymentResponse;
import com.bookworm.entity.Order;
import com.bookworm.entity.OrderPaymentStatus;
import com.bookworm.entity.OrderStatus;
import com.bookworm.entity.Payment;
import com.bookworm.entity.PaymentMethod;
import com.bookworm.entity.PaymentStatus;
import com.bookworm.entity.Role;
import com.bookworm.repository.OrderRepository;
import com.bookworm.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final int USER_ID = 1;
    private static final int ORDER_ID = 50;
    private static final String TXN = "TXN-AB12CD34";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 10, 10, 0);

    @Mock
    private OrderRepository orders;
    @Mock
    private PaymentRepository payments;

    private PaymentService service;
    private Order order;

    @BeforeEach
    void setUp() {
        service = new PaymentService(orders, payments, Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC));
        order = new Order();
        order.setId(ORDER_ID);
        order.setUser(TestData.user(USER_ID, Role.REGISTERED, 0));
        order.setStatus(OrderStatus.CONFIRMED);
        order.setTotalAmount(new BigDecimal("525.00"));
    }

    private void stubOrder() {
        when(orders.findForUpdateByIdAndUserId(ORDER_ID, USER_ID)).thenReturn(Optional.of(order));
    }

    private Payment intent(PaymentMethod method, PaymentStatus status) {
        Payment payment = new Payment();
        payment.setId(70);
        payment.setOrder(order);
        payment.setPaymentMethod(method);
        payment.setAmount(order.getTotalAmount());
        payment.setTransactionId(TXN);
        payment.setStatus(status);
        payment.setCreatedAt(NOW);
        return payment;
    }

    private void stubConfirmLookup(Payment payment) {
        when(payments.findOrderIdByTransactionId(TXN)).thenReturn(Optional.of(ORDER_ID));
        stubOrder();
        when(payments.findByTransactionId(TXN)).thenReturn(Optional.of(payment));
    }

    private static ConfirmPaymentRequest card(String number) {
        return new ConfirmPaymentRequest(TXN, number, null, null);
    }

    // ---------------------------------------------------------------- initiate

    @Test
    @DisplayName("initiate: creates an INITIATED INR payment for the order total with a TXN-XXXXXXXX id")
    void initiateCreatesPaymentIntent() {
        stubOrder();
        when(payments.findFirstByOrderIdAndStatusOrderByIdDesc(ORDER_ID, PaymentStatus.INITIATED))
                .thenReturn(Optional.empty());
        when(payments.existsByTransactionId(any())).thenReturn(false);
        when(payments.saveAndFlush(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse response = service.initiate(USER_ID, new InitiatePaymentRequest(ORDER_ID, PaymentMethod.UPI));

        assertThat(response.status()).isEqualTo(PaymentStatus.INITIATED);
        assertThat(response.paymentMethod()).isEqualTo(PaymentMethod.UPI);
        assertThat(response.orderId()).isEqualTo(ORDER_ID);
        assertThat(response.amount()).isEqualByComparingTo("525.00");
        assertThat(response.currency()).isEqualTo("INR");
        assertThat(response.transactionId()).matches("TXN-[0-9A-F]{8}");
        assertThat(response.createdAt()).isEqualTo(NOW);
        assertThat(response.orderPaymentStatus()).isEqualTo(OrderPaymentStatus.PENDING);
    }

    @Test
    @DisplayName("initiate: an unpaid order with an open intent re-uses it and only updates the method")
    void initiateReusesOpenIntent() {
        Payment open = intent(PaymentMethod.UPI, PaymentStatus.INITIATED);
        stubOrder();
        when(payments.findFirstByOrderIdAndStatusOrderByIdDesc(ORDER_ID, PaymentStatus.INITIATED))
                .thenReturn(Optional.of(open));
        when(payments.saveAndFlush(open)).thenReturn(open);

        PaymentResponse response = service.initiate(USER_ID, new InitiatePaymentRequest(ORDER_ID, PaymentMethod.CARD));

        assertThat(response.transactionId()).isEqualTo(TXN);
        assertThat(response.paymentMethod()).isEqualTo(PaymentMethod.CARD);
        verify(payments, never()).existsByTransactionId(any());
    }

    @Test
    @DisplayName("initiate: a generated id that already exists is not used")
    void initiateAvoidsTransactionIdCollisions() {
        stubOrder();
        when(payments.findFirstByOrderIdAndStatusOrderByIdDesc(ORDER_ID, PaymentStatus.INITIATED))
                .thenReturn(Optional.empty());
        when(payments.existsByTransactionId(any())).thenReturn(true, false);
        when(payments.saveAndFlush(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        service.initiate(USER_ID, new InitiatePaymentRequest(ORDER_ID, PaymentMethod.COD));

        verify(payments, times(2)).existsByTransactionId(any());
    }

    @Test
    @DisplayName("initiate: another user's or unknown order gives 404")
    void initiateUnknownOrder() {
        when(orders.findForUpdateByIdAndUserId(ORDER_ID, USER_ID)).thenReturn(Optional.empty());

        assertApiError(() -> service.initiate(USER_ID, new InitiatePaymentRequest(ORDER_ID, PaymentMethod.UPI)),
                HttpStatus.NOT_FOUND, "NOT_FOUND");

        verify(payments, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("initiate: a cancelled order gives 409 ORDER_CANCELLED")
    void initiateCancelledOrder() {
        order.setStatus(OrderStatus.CANCELLED);
        stubOrder();

        assertApiError(() -> service.initiate(USER_ID, new InitiatePaymentRequest(ORDER_ID, PaymentMethod.UPI)),
                HttpStatus.CONFLICT, "ORDER_CANCELLED");

        verify(payments, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("initiate: an already paid order gives 409 ALREADY_PAID")
    void initiatePaidOrder() {
        order.setPaymentStatus(OrderPaymentStatus.PAID);
        stubOrder();

        assertApiError(() -> service.initiate(USER_ID, new InitiatePaymentRequest(ORDER_ID, PaymentMethod.UPI)),
                HttpStatus.CONFLICT, "ALREADY_PAID");
    }

    // ----------------------------------------------------------------- confirm

    @Test
    @DisplayName("confirm: a valid card is charged, the payment is SUCCESS and the order becomes PAID")
    void confirmCardSuccess() {
        Payment payment = intent(PaymentMethod.CARD, PaymentStatus.INITIATED);
        stubConfirmLookup(payment);
        when(payments.saveAndFlush(payment)).thenReturn(payment);

        PaymentResponse response = service.confirm(USER_ID, card("4111 1111 1111 1111"));

        assertThat(response.status()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(response.transactionId()).isEqualTo(TXN);
        assertThat(response.failureReason()).isNull();
        assertThat(response.orderPaymentStatus()).isEqualTo(OrderPaymentStatus.PAID);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(order.getPaymentStatus()).isEqualTo(OrderPaymentStatus.PAID);
    }

    @Test
    @DisplayName("confirm: a card ending in 0000 is declined - payment FAILED, order stays PENDING, no error")
    void confirmCardDeclined() {
        Payment payment = intent(PaymentMethod.CARD, PaymentStatus.INITIATED);
        stubConfirmLookup(payment);
        when(payments.saveAndFlush(payment)).thenReturn(payment);

        PaymentResponse response = service.confirm(USER_ID, card("4111-1111-1111-0000"));

        assertThat(response.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(response.failureReason()).isNotBlank();
        assertThat(response.orderPaymentStatus()).isEqualTo(OrderPaymentStatus.PENDING);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(order.getPaymentStatus()).isEqualTo(OrderPaymentStatus.PENDING);
    }

    @Test
    @DisplayName("confirm: a card that only contains 0000 elsewhere is not declined")
    void confirmCardWithZerosInTheMiddleSucceeds() {
        Payment payment = intent(PaymentMethod.CARD, PaymentStatus.INITIATED);
        stubConfirmLookup(payment);
        when(payments.saveAndFlush(payment)).thenReturn(payment);

        assertThat(service.confirm(USER_ID, card("4000000011112222")).status()).isEqualTo(PaymentStatus.SUCCESS);
    }

    @Test
    @DisplayName("confirm: UPI succeeds with a UPI id")
    void confirmUpiSuccess() {
        Payment payment = intent(PaymentMethod.UPI, PaymentStatus.INITIATED);
        stubConfirmLookup(payment);
        when(payments.saveAndFlush(payment)).thenReturn(payment);

        PaymentResponse response = service.confirm(USER_ID,
                new ConfirmPaymentRequest(TXN, null, "reader@examplebank", null));

        assertThat(response.status()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(order.getPaymentStatus()).isEqualTo(OrderPaymentStatus.PAID);
    }

    @Test
    @DisplayName("confirm: net banking succeeds with a bank name")
    void confirmNetBankingSuccess() {
        Payment payment = intent(PaymentMethod.NET_BANKING, PaymentStatus.INITIATED);
        stubConfirmLookup(payment);
        when(payments.saveAndFlush(payment)).thenReturn(payment);

        PaymentResponse response = service.confirm(USER_ID, new ConfirmPaymentRequest(TXN, null, null, "HDFC Bank"));

        assertThat(response.status()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(order.getPaymentStatus()).isEqualTo(OrderPaymentStatus.PAID);
    }

    @Test
    @DisplayName("confirm: cash on delivery needs no details and succeeds")
    void confirmCodSuccess() {
        Payment payment = intent(PaymentMethod.COD, PaymentStatus.INITIATED);
        stubConfirmLookup(payment);
        when(payments.saveAndFlush(payment)).thenReturn(payment);

        PaymentResponse response = service.confirm(USER_ID, new ConfirmPaymentRequest(TXN, null, null, null));

        assertThat(response.status()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(order.getPaymentStatus()).isEqualTo(OrderPaymentStatus.PAID);
    }

    @Test
    @DisplayName("confirm: missing or malformed card details give 400 and the payment stays INITIATED")
    void confirmRejectsInvalidDetails() {
        Payment card = intent(PaymentMethod.CARD, PaymentStatus.INITIATED);
        stubConfirmLookup(card);

        assertApiError(() -> service.confirm(USER_ID, card(null)), HttpStatus.BAD_REQUEST, "INVALID_CARD");
        assertApiError(() -> service.confirm(USER_ID, card("1234")), HttpStatus.BAD_REQUEST, "INVALID_CARD");
        assertApiError(() -> service.confirm(USER_ID, card("4111 1111 abcd 1111")), HttpStatus.BAD_REQUEST,
                "INVALID_CARD");

        assertThat(card.getStatus()).isEqualTo(PaymentStatus.INITIATED);
        assertThat(order.getPaymentStatus()).isEqualTo(OrderPaymentStatus.PENDING);
        verify(payments, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("confirm: UPI without an id and net banking without a bank give 400")
    void confirmRejectsMissingUpiAndBank() {
        Payment payment = intent(PaymentMethod.UPI, PaymentStatus.INITIATED);
        stubConfirmLookup(payment);
        assertApiError(() -> service.confirm(USER_ID, new ConfirmPaymentRequest(TXN, null, " ", null)),
                HttpStatus.BAD_REQUEST, "UPI_ID_REQUIRED");

        payment.setPaymentMethod(PaymentMethod.NET_BANKING);
        assertApiError(() -> service.confirm(USER_ID, new ConfirmPaymentRequest(TXN, null, null, null)),
                HttpStatus.BAD_REQUEST, "BANK_REQUIRED");
    }

    @Test
    @DisplayName("confirm: an unknown transaction id gives 404")
    void confirmUnknownTransaction() {
        when(payments.findOrderIdByTransactionId(TXN)).thenReturn(Optional.empty());

        assertApiError(() -> service.confirm(USER_ID, card("4111111111111111")), HttpStatus.NOT_FOUND, "NOT_FOUND");
    }

    @Test
    @DisplayName("confirm: another user's payment gives 404 and nothing changes")
    void confirmForeignPayment() {
        when(payments.findOrderIdByTransactionId(TXN)).thenReturn(Optional.of(ORDER_ID));
        when(orders.findForUpdateByIdAndUserId(ORDER_ID, 2)).thenReturn(Optional.empty());

        assertApiError(() -> service.confirm(2, card("4111111111111111")), HttpStatus.NOT_FOUND, "NOT_FOUND");

        assertThat(order.getPaymentStatus()).isEqualTo(OrderPaymentStatus.PENDING);
        verify(payments, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("confirm: a payment that was already processed gives 409 PAYMENT_NOT_PENDING")
    void confirmTwice() {
        for (PaymentStatus processed : new PaymentStatus[] {PaymentStatus.SUCCESS, PaymentStatus.FAILED}) {
            stubConfirmLookup(intent(PaymentMethod.CARD, processed));

            assertApiError(() -> service.confirm(USER_ID, card("4111111111111111")), HttpStatus.CONFLICT,
                    "PAYMENT_NOT_PENDING");
        }
        verify(payments, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("confirm: an order cancelled after initiation cannot be paid")
    void confirmCancelledOrder() {
        order.setStatus(OrderStatus.CANCELLED);
        stubConfirmLookup(intent(PaymentMethod.CARD, PaymentStatus.INITIATED));

        assertApiError(() -> service.confirm(USER_ID, card("4111111111111111")), HttpStatus.CONFLICT,
                "ORDER_CANCELLED");
    }

    @Test
    @DisplayName("confirm: an order that was paid through another payment gives 409 ALREADY_PAID")
    void confirmAlreadyPaidOrder() {
        order.setPaymentStatus(OrderPaymentStatus.PAID);
        stubConfirmLookup(intent(PaymentMethod.CARD, PaymentStatus.INITIATED));

        assertApiError(() -> service.confirm(USER_ID, card("4111111111111111")), HttpStatus.CONFLICT,
                "ALREADY_PAID");
    }

    @Test
    @DisplayName("confirm: card details are never persisted or printed")
    void cardNumberIsNotStored() {
        Payment payment = intent(PaymentMethod.CARD, PaymentStatus.INITIATED);
        stubConfirmLookup(payment);
        when(payments.saveAndFlush(payment)).thenReturn(payment);

        service.confirm(USER_ID, card("4111111111111111"));

        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(payments).saveAndFlush(saved.capture());
        assertThat(saved.getValue().toString()).doesNotContain("4111111111111111");
        assertThat(card("4111111111111111").toString()).doesNotContain("4111111111111111");
    }
}
