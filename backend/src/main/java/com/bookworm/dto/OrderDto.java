package com.bookworm.dto;

import com.bookworm.dto.AddressDto.AddressResponse;
import com.bookworm.dto.CartDto.CartResponse;
import com.bookworm.dto.PaymentDto.PaymentResponse;
import com.bookworm.entity.OrderItem;
import com.bookworm.entity.OrderPaymentStatus;
import com.bookworm.entity.OrderStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class OrderDto {

    private OrderDto() {
    }

    public record CreateOrderRequest(
            @NotNull Integer addressId,
            @Size(max = 50) String couponCode,
            @Min(0) Integer giftPointsToRedeem) {
    }

    public record OrderItemResponse(Integer bookId, String title, String authorName, String coverImageUrl,
                                    int quantity, BigDecimal unitPrice, BigDecimal lineTotal) {

        public static OrderItemResponse from(OrderItem item) {
            var book = item.getBook();
            return new OrderItemResponse(book == null ? null : book.getId(),
                    book == null ? "Book no longer available" : book.getTitle(),
                    book == null || book.getAuthor() == null ? null : book.getAuthor().getName(),
                    book == null ? null : book.getCoverImageUrl(), item.getQuantity(), item.getUnitPrice(),
                    item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
        }
    }

    /**
     * The database stores a single {@code discount_amount} (coupon + gift points). The split into
     * {@code couponDiscount} / {@code giftPointsDiscount} / {@code giftPointsRedeemed} is only known when the order is
     * created, so those three fields are populated in the create response and are null otherwise.
     * An order can be cancelled while {@code cancellable} is true, i.e. until {@code cancellableUntil}
     * (placement time + 48 hours).
     */
    public record OrderResponse(Integer id, OrderStatus status, List<OrderItemResponse> items, BigDecimal subtotal,
                                BigDecimal tax, BigDecimal deliveryCharges, BigDecimal discountAmount,
                                String couponCode, BigDecimal couponDiscount, Integer giftPointsRedeemed,
                                BigDecimal giftPointsDiscount, BigDecimal totalAmount, AddressResponse address,
                                OrderPaymentStatus paymentStatus, PaymentResponse payment, LocalDateTime createdAt,
                                LocalDateTime cancellableUntil, boolean cancellable) {
    }

    /** Result of "Buy It Again". {@code skippedItems} counts order lines whose book no longer exists. */
    public record ReorderResponse(CartResponse cart, int skippedItems) {
    }
}
