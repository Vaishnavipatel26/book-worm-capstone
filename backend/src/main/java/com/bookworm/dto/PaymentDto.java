package com.bookworm.dto;

import com.bookworm.entity.PaymentMethod;
import com.bookworm.entity.PaymentStatus;
import com.bookworm.entity.OrderStatus;
import com.bookworm.entity.Payment;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class PaymentDto {

    private PaymentDto() {
    }

    /**
     * Card details are never accepted: cards are paid with a token issued by the gateway's client SDK.
     * paymentToken is required for CREDIT_CARD / DEBIT_CARD, upiId for UPI, walletProvider for WALLET.
     */
    public record PaymentRequest(
            @NotNull PaymentMethod method,
            @Size(max = 255) String paymentToken,
            @Pattern(regexp = "^[A-Za-z0-9._-]{2,64}@[A-Za-z]{2,64}$", message = "invalid UPI id") String upiId,
            @Size(max = 50) String walletProvider) {
    }

    public record PaymentResponse(Integer id, Integer orderId, PaymentMethod method, BigDecimal amount,
                                  PaymentStatus status, String transactionRef, LocalDateTime paidAt,
                                  OrderStatus orderStatus) {

        public static PaymentResponse from(Payment p) {
            return new PaymentResponse(p.getId(), p.getOrder().getId(), p.getPaymentMethod(), p.getPayableAmount(),
                    p.getStatus(), p.getTransactionRef(), p.getPaidAt(), p.getOrder().getStatus());
        }
    }
}
