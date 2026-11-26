package com.bookworm.dto;

import com.bookworm.dto.BookDto.BookResponse;
import com.bookworm.entity.CartItem;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

public final class CartDto {

    private CartDto() {
    }

    public static final int MAX_QUANTITY = 20;

    public record CartAddRequest(@NotNull Integer bookId, @Min(1) @Max(MAX_QUANTITY) Integer quantity) {
    }

    public record CartUpdateRequest(@NotNull @Min(1) @Max(MAX_QUANTITY) Integer quantity) {
    }

    public record CartItemResponse(Integer id, BookResponse book, int quantity, BigDecimal unitPrice,
                                   BigDecimal lineTotal) {

        public static CartItemResponse from(CartItem item) {
            BigDecimal unit = item.getBook().getPrice();
            return new CartItemResponse(item.getId(), BookResponse.from(item.getBook()), item.getQuantity(), unit,
                    unit.multiply(BigDecimal.valueOf(item.getQuantity())));
        }
    }

    /** {@code itemCount} is the total quantity (the badge on the cart icon). */
    public record CartResponse(List<CartItemResponse> items, int itemCount, BigDecimal subtotal) {

        public static CartResponse from(List<CartItem> cartItems) {
            List<CartItemResponse> items = cartItems.stream().map(CartItemResponse::from).toList();
            int count = items.stream().mapToInt(CartItemResponse::quantity).sum();
            BigDecimal subtotal = items.stream().map(CartItemResponse::lineTotal)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            return new CartResponse(items, count, subtotal);
        }
    }
}
