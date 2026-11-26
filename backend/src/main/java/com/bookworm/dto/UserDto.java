package com.bookworm.dto;

import com.bookworm.entity.Role;
import com.bookworm.entity.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class UserDto {

    private UserDto() {
    }

    public static final String PHONE_REGEX = "^\\+?[0-9]{10,15}$";

    public record RegisterRequest(
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName,
            @NotBlank @Email @Size(max = 150) String email,
            @Pattern(regexp = PHONE_REGEX, message = "must be 10-15 digits, optionally starting with +") String phone,
            // BCrypt only uses the first 72 bytes, so longer passwords are rejected rather than silently truncated.
            @NotBlank @Size(min = 12, max = 72) String password) {
    }

    public record LoginRequest(
            @NotBlank @Email @Size(max = 150) String email,
            @NotBlank @Size(max = 72) String password) {
    }

    public record AuthResponse(String accessToken, String tokenType, long expiresIn, Role userType,
                               UserResponse user) {
    }

    public record UserResponse(Integer id, String firstName, String lastName, String email, String phone, Role role,
                               int giftPoints, LocalDateTime createdAt) {

        public static UserResponse from(User u) {
            return new UserResponse(u.getId(), u.getFirstName(), u.getLastName(), u.getEmail(), u.getPhone(),
                    u.getRole(), u.giftPointsBalance(), u.getCreatedAt());
        }
    }

    /** Partial update: null fields are left unchanged. */
    public record UpdateProfileRequest(
            @Size(min = 1, max = 100) String firstName,
            @Size(min = 1, max = 100) String lastName,
            @Pattern(regexp = PHONE_REGEX, message = "must be 10-15 digits, optionally starting with +") String phone) {
    }

    public record GiftPointsResponse(int balance, BigDecimal pointValue, BigDecimal balanceValue) {
    }
}
