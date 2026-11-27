package com.bookworm.dto;

import com.bookworm.entity.OrderPaymentStatus;
import com.bookworm.entity.Payment;
import com.bookworm.entity.PaymentMethod;
import com.bookworm.entity.PaymentStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class PaymentDto {

    private PaymentDto() {
    }

    public record InitiatePaymentRequest(@NotNull Integer orderId, @NotNull PaymentMethod paymentMethod) {
    }

    /**
     * Details for the method chosen at initiation: cardNumber for CARD, upiId for UPI, bankName for NET_BANKING,
     * nothing for COD. Demo gateway: the card number is only inspected in memory (it is never stored or logged),
     * so {@link #toString()} masks it. A real gateway integration must use a gateway-issued token instead.
     */
    public record ConfirmPaymentRequest(
            @NotBlank @Size(max = 100) String transactionId,
            @Size(max = 32) String cardNumber,
            @Pattern(regexp = "^[A-Za-z0-9._-]{2,64}@[A-Za-z]{2,64}$", message = "invalid UPI id") String upiId,
            @Size(max = 100) String bankName) {

        @Override
        public String toString() {
            return "ConfirmPaymentRequest[transactionId=" + transactionId + ", cardNumber="
                    + (cardNumber == null ? "null" : "****") + ", upiId=" + (upiId == null ? "null" : "****")
                    + ", bankName=" + bankName + "]";
        }
    }

    /**
     * {@code orderPaymentStatus} is the order's payment state (PENDING / PAID / REFUNDED).
     * {@code failureReason} is only set on the response of a FAILED confirmation; it is not stored.
     */
    public record PaymentResponse(Integer id, Integer orderId, PaymentMethod paymentMethod, BigDecimal amount,
                                  String currency, String transactionId, PaymentStatus status,
                                  LocalDateTime createdAt, OrderPaymentStatus orderPaymentStatus,
                                  String failureReason) {

        public static PaymentResponse from(Payment p) {
            return from(p, null);
        }

        public static PaymentResponse from(Payment p, String failureReason) {
            return new PaymentResponse(p.getId(), p.getOrder().getId(), p.getPaymentMethod(), p.getAmount(),
                    p.getCurrency(), p.getTransactionId(), p.getStatus(), p.getCreatedAt(),
                    p.getOrder().getPaymentStatus(), failureReason);
        }
    }
}
