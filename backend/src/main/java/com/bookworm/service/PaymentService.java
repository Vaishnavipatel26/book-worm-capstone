package com.bookworm.service;

import com.bookworm.dto.PaymentDto.ConfirmPaymentRequest;
import com.bookworm.dto.PaymentDto.InitiatePaymentRequest;
import com.bookworm.dto.PaymentDto.PaymentResponse;
import com.bookworm.entity.Order;
import com.bookworm.entity.OrderPaymentStatus;
import com.bookworm.entity.OrderStatus;
import com.bookworm.entity.Payment;
import com.bookworm.entity.PaymentMethod;
import com.bookworm.entity.PaymentStatus;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.OrderRepository;
import com.bookworm.repository.PaymentRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Demo payment gateway. {@link #initiate} creates a payment intent (status INITIATED) for an order and
 * {@link #confirm} processes the payment details, marking the payment SUCCESS or FAILED. A card number ending in
 * {@value #DEMO_DECLINED_SUFFIX} is declined. Card numbers, UPI ids and bank names are only inspected in memory:
 * they are never stored or logged. Replace {@link #charge} with a real gateway call (using a gateway-issued token)
 * to go live.
 */
@Service
public class PaymentService {

    /** Demo rule: cards whose number ends with this are declined. */
    static final String DEMO_DECLINED_SUFFIX = "0000";
    static final String DECLINED_REASON = "Payment declined by the card issuer";

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final Pattern CARD_DIGITS = Pattern.compile("\\d{12,19}");

    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final Clock clock;

    public PaymentService(OrderRepository orders, PaymentRepository payments, Clock clock) {
        this.orders = orders;
        this.payments = payments;
        this.clock = clock;
    }

    /** Creates (or re-uses) the open payment intent of an order. */
    @Transactional
    public PaymentResponse initiate(int userId, InitiatePaymentRequest request) {
        // Row lock: concurrent initiate/confirm calls for the same order are processed one after the other.
        Order order = orders.findForUpdateByIdAndUserId(request.orderId(), userId)
                .orElseThrow(() -> ApiException.notFound("Order not found"));
        assertPayable(order);

        Payment payment = payments.findFirstByOrderIdAndStatusOrderByIdDesc(order.getId(), PaymentStatus.INITIATED)
                .orElseGet(() -> {
                    Payment created = new Payment();
                    created.setOrder(order);
                    created.setAmount(order.getTotalAmount());
                    created.setCurrency(Payment.DEFAULT_CURRENCY);
                    created.setTransactionId(newTransactionId());
                    created.setStatus(PaymentStatus.INITIATED);
                    created.setCreatedAt(LocalDateTime.now(clock));
                    return created;
                });
        payment.setPaymentMethod(request.paymentMethod());
        Payment saved = payments.saveAndFlush(payment);
        log.info("Payment initiated orderId={} paymentId={} method={}", order.getId(), saved.getId(),
                saved.getPaymentMethod());
        return PaymentResponse.from(saved);
    }

    /**
     * Processes the payment details. A declined payment is a normal outcome: it is returned with status FAILED (and
     * a failureReason) rather than as an error, and the order stays unpaid. A FAILED payment is final; initiate a
     * new one to retry.
     */
    @Transactional
    public PaymentResponse confirm(int userId, ConfirmPaymentRequest request) {
        Integer orderId = payments.findOrderIdByTransactionId(request.transactionId())
                .orElseThrow(() -> ApiException.notFound("Payment not found"));
        Order order = orders.findForUpdateByIdAndUserId(orderId, userId)
                .orElseThrow(() -> ApiException.notFound("Payment not found"));
        Payment payment = payments.findByTransactionId(request.transactionId())
                .orElseThrow(() -> ApiException.notFound("Payment not found"));
        if (payment.getStatus() != PaymentStatus.INITIATED) {
            throw ApiException.conflict("PAYMENT_NOT_PENDING", "This payment has already been processed");
        }
        assertPayable(order);
        validateDetails(payment.getPaymentMethod(), request);

        boolean approved = charge(payment.getPaymentMethod(), request);
        payment.setStatus(approved ? PaymentStatus.SUCCESS : PaymentStatus.FAILED);
        if (approved) {
            order.setPaymentStatus(OrderPaymentStatus.PAID);
        }
        payments.saveAndFlush(payment);
        log.info("Payment processed orderId={} paymentId={} method={} status={}", orderId, payment.getId(),
                payment.getPaymentMethod(), payment.getStatus());
        return PaymentResponse.from(payment, approved ? null : DECLINED_REASON);
    }

    private static void assertPayable(Order order) {
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw ApiException.conflict("ORDER_CANCELLED", "A cancelled order cannot be paid");
        }
        if (order.getPaymentStatus() == OrderPaymentStatus.PAID) {
            throw ApiException.conflict("ALREADY_PAID", "This order has already been paid");
        }
    }

    /** Demo gateway decision. Inspects the card number in memory only. */
    private static boolean charge(PaymentMethod method, ConfirmPaymentRequest request) {
        if (method == PaymentMethod.CARD) {
            return !normalizeCard(request.cardNumber()).endsWith(DEMO_DECLINED_SUFFIX);
        }
        return true;
    }

    private static void validateDetails(PaymentMethod method, ConfirmPaymentRequest request) {
        switch (method) {
            case CARD -> {
                if (isBlank(request.cardNumber()) || !CARD_DIGITS.matcher(normalizeCard(request.cardNumber())).matches()) {
                    throw ApiException.badRequest("INVALID_CARD", "A valid card number is required");
                }
            }
            case UPI -> {
                if (isBlank(request.upiId())) {
                    throw ApiException.badRequest("UPI_ID_REQUIRED", "upiId is required for UPI payments");
                }
            }
            case NET_BANKING -> {
                if (isBlank(request.bankName())) {
                    throw ApiException.badRequest("BANK_REQUIRED", "bankName is required for net banking payments");
                }
            }
            case COD -> {
                // Nothing to validate: the amount is collected on delivery.
            }
        }
    }

    private static String normalizeCard(String cardNumber) {
        return cardNumber == null ? "" : cardNumber.replaceAll("[\\s-]", "");
    }

    private String newTransactionId() {
        String id;
        do {
            id = "TXN-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
        } while (payments.existsByTransactionId(id));
        return id;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
