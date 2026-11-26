package com.bookworm.controller;

import com.bookworm.dto.AddressDto.AddressRequest;
import com.bookworm.dto.AddressDto.AddressResponse;
import com.bookworm.dto.UserDto.GiftPointsResponse;
import com.bookworm.dto.UserDto.UpdateProfileRequest;
import com.bookworm.dto.UserDto.UserResponse;
import com.bookworm.security.CurrentUser;
import com.bookworm.service.AddressService;
import com.bookworm.service.UserService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/me")
@CrossOrigin(origins = "*")
@Tag(name = "Users")
public class UserController {

    private final UserService users;
    private final AddressService addresses;
    private final CurrentUser currentUser;

    public UserController(UserService users, AddressService addresses, CurrentUser currentUser) {
        this.users = users;
        this.addresses = addresses;
        this.currentUser = currentUser;
    }

    @GetMapping
    public UserResponse profile() {
        return users.profile(currentUser.id());
    }

    @PatchMapping
    public UserResponse updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        return users.updateProfile(currentUser.requireRegistered(), request);
    }

    @GetMapping("/gift-points")
    public GiftPointsResponse giftPoints() {
        return users.giftPoints(currentUser.requireRegistered());
    }

    @GetMapping("/addresses")
    public List<AddressResponse> listAddresses() {
        return addresses.list(currentUser.requireRegistered());
    }

    @PostMapping("/addresses")
    @ResponseStatus(HttpStatus.CREATED)
    public AddressResponse createAddress(@Valid @RequestBody AddressRequest request) {
        return addresses.create(currentUser.requireRegistered(), request);
    }

    @PutMapping("/addresses/{addressId}")
    public AddressResponse updateAddress(@PathVariable int addressId, @Valid @RequestBody AddressRequest request) {
        return addresses.update(currentUser.requireRegistered(), addressId, request);
    }

    @DeleteMapping("/addresses/{addressId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAddress(@PathVariable int addressId) {
        addresses.delete(currentUser.requireRegistered(), addressId);
    }
}
