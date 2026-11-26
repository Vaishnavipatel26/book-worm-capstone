package com.bookworm.dto;

import com.bookworm.entity.Author;
import com.bookworm.entity.Book;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

public final class BookDto {

    private BookDto() {
    }

    public record AuthorRef(Integer id, String name) {
    }

    public record AuthorResponse(Integer id, String name, String bio, String avatarUrl) {

        public static AuthorResponse from(Author a) {
            return new AuthorResponse(a.getId(), a.getName(), a.getBio(), a.getAvatarUrl());
        }
    }

    /** Used for lists and for the detail view. {@code format} is the label stored in the database. */
    public record BookResponse(Integer id, String title, AuthorRef author, String publisher, String description,
                               String category, List<String> subTags, String format, String language,
                               BigDecimal price, String deliveryEstimate, BigDecimal rating, Integer copiesSold,
                               String coverImageUrl, boolean recommended, boolean bestseller, boolean newLaunch) {

        public static BookResponse from(Book b) {
            AuthorRef author = b.getAuthor() == null ? null
                    : new AuthorRef(b.getAuthor().getId(), b.getAuthor().getName());
            List<String> tags = b.getSubTags() == null || b.getSubTags().isBlank() ? List.of()
                    : Arrays.stream(b.getSubTags().split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
            return new BookResponse(b.getId(), b.getTitle(), author, b.getPublisher(), b.getDescription(),
                    b.getCategory(), tags, b.getFormat() == null ? null : b.getFormat().getLabel(), b.getLanguage(),
                    b.getPrice(), b.getDeliveryEstimate(), b.getRating(), b.getCopiesSold(), b.getCoverImageUrl(),
                    Boolean.TRUE.equals(b.getRecommended()), Boolean.TRUE.equals(b.getBestseller()),
                    Boolean.TRUE.equals(b.getNewLaunch()));
        }
    }
}
