package com.bookworm.dto;

import com.bookworm.entity.Address;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AddressDto {

    private AddressDto() {
    }

    public record AddressRequest(
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName,
            @NotBlank @Size(max = 500) String addressLine,
            @Email @Size(max = 150) String email,
            @Pattern(regexp = UserDto.PHONE_REGEX, message = "must be 10-15 digits, optionally starting with +")
            String phone,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Size(max = 100) String state,
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9 -]{3,20}$", message = "invalid PIN / postal code") String pin,
            @Size(max = 100) String country) {
    }

    public record AddressResponse(Integer id, String firstName, String lastName, String addressLine, String email,
                                  String phone, String city, String state, String pin, String country) {

        public static AddressResponse from(Address a) {
            return new AddressResponse(a.getId(), a.getFirstName(), a.getLastName(), a.getAddressLine(),
                    a.getEmail(), a.getPhone(), a.getCity(), a.getState(), a.getPin(), a.getCountry());
        }
    }
}
