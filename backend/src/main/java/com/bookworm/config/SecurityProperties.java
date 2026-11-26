package com.bookworm.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** JWT settings. The secret must come from the environment (JWT_SECRET) and be at least 32 characters. */
@Validated
@ConfigurationProperties(prefix = "bookworm.security")
public record SecurityProperties(
        @NotBlank @Size(min = 32, message = "JWT secret must be at least 32 characters") String jwtSecret,
        @NotBlank String jwtIssuer,
        @Min(1) long jwtTtlMinutes) {
}
