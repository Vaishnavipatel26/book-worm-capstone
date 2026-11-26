package com.bookworm.service;

import com.bookworm.dto.PaymentDto.PaymentRequest;
import com.bookworm.dto.PaymentDto.PaymentResponse;
import com.bookworm.entity.Order;
import com.bookworm.entity.OrderStatus;
import com.bookworm.entity.Payment;
import com.bookworm.entity.PaymentMethod;
import com.bookworm.entity.PaymentStatus;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.OrderRepository;
import com.bookworm.repository.PaymentRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records payments for orders. No real payment gateway is wired in: a valid request is recorded as SUCCESS with a
 * generated transaction reference. Replace {@link #charge(PaymentRequest)} with the gateway call to go live.
 */
@Service
public class PaymentService {

    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final Clock clock;

    public PaymentService(OrderRepository orders, PaymentRepository payments, Clock clock) {
        this.orders = orders;
        this.payments = payments;
        this.clock = clock;
    }

    @Transactional
    public PaymentResponse pay(int userId, int orderId, PaymentRequest request) {
        validate(request);
        // Row lock: two concurrent pay requests for the same order are processed one after the other.
        Order order = orders.findForUpdateByIdAndUserId(orderId, userId)
                .orElseThrow(() -> ApiException.notFound("Order not found"));
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw ApiException.conflict("ORDER_CANCELLED", "A cancelled order cannot be paid");
        }
        if (payments.existsByOrderIdAndStatus(orderId, PaymentStatus.SUCCESS)) {
            throw ApiException.conflict("ALREADY_PAID", "This order has already been paid");
        }

        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setPaymentMethod(request.method());
        payment.setPayableAmount(order.getTotalAmount());
        payment.setStatus(charge(request));
        payment.setTransactionRef("TXN-" + UUID.randomUUID());
        payment.setPaidAt(LocalDateTime.now(clock));
        return PaymentResponse.from(payments.saveAndFlush(payment));
    }

    /** Placeholder for the gateway call. */
    private PaymentStatus charge(PaymentRequest request) {
        return PaymentStatus.SUCCESS;
    }

    private static void validate(PaymentRequest request) {
        PaymentMethod method = request.method();
        boolean card = method == PaymentMethod.CREDIT_CARD || method == PaymentMethod.DEBIT_CARD;
        if (card && isBlank(request.paymentToken())) {
            throw ApiException.badRequest("PAYMENT_TOKEN_REQUIRED", "paymentToken is required for card payments");
        }
        if (method == PaymentMethod.UPI && isBlank(request.upiId())) {
            throw ApiException.badRequest("UPI_ID_REQUIRED", "upiId is required for UPI payments");
        }
        if (method == PaymentMethod.WALLET && isBlank(request.walletProvider())) {
            throw ApiException.badRequest("WALLET_PROVIDER_REQUIRED", "walletProvider is required for wallet payments");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
