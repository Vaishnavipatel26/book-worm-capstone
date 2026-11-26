package com.bookworm.dto;

import com.bookworm.dto.BookDto.BookResponse;
import com.bookworm.entity.Wishlist;
import jakarta.validation.constraints.NotNull;

public final class WishlistDto {

    private WishlistDto() {
    }

    public record WishlistAddRequest(@NotNull Integer bookId) {
    }

    public record WishlistItemResponse(Integer id, BookResponse book) {

        public static WishlistItemResponse from(Wishlist w) {
            return new WishlistItemResponse(w.getId(), BookResponse.from(w.getBook()));
        }
    }
}
