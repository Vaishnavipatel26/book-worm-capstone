package com.bookworm.dto;

import com.bookworm.entity.Review;
import com.bookworm.entity.User;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public final class ReviewDto {

    private ReviewDto() {
    }

    public record ReviewRequest(@NotNull @Min(1) @Max(5) Integer rating, @Size(max = 5000) String comment) {
    }

    public record ReviewResponse(Integer id, Integer bookId, String reviewerName, Integer rating, String comment,
                                 LocalDateTime createdAt) {

        public static ReviewResponse from(Review r) {
            return new ReviewResponse(r.getId(), r.getBook().getId(), displayName(r.getUser()), r.getRating(),
                    r.getComment(), r.getCreatedAt());
        }

        /** First name and last initial only - full names are not exposed publicly. */
        private static String displayName(User u) {
            if (u == null) {
                return "Anonymous";
            }
            String last = u.getLastName() == null || u.getLastName().isBlank() ? ""
                    : " " + u.getLastName().trim().charAt(0) + ".";
            return u.getFirstName() + last;
        }
    }
}
