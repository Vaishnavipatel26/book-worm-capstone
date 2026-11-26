package com.bookworm.controller;

import com.bookworm.dto.CartDto.CartAddRequest;
import com.bookworm.dto.CartDto.CartResponse;
import com.bookworm.dto.CartDto.CartUpdateRequest;
import com.bookworm.security.CurrentUser;
import com.bookworm.service.CartService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The cart is available to guests and registered users alike (any valid token). */
@RestController
@RequestMapping("/api/cart")
@CrossOrigin(origins = "*")
@Tag(name = "Cart")
public class CartController {

    private final CartService cart;
    private final CurrentUser currentUser;

    public CartController(CartService cart, CurrentUser currentUser) {
        this.cart = cart;
        this.currentUser = currentUser;
    }

    @GetMapping
    public CartResponse get() {
        return cart.get(currentUser.id());
    }

    @PostMapping("/items")
    @ResponseStatus(HttpStatus.CREATED)
    public CartResponse add(@Valid @RequestBody CartAddRequest request) {
        return cart.add(currentUser.id(), request.bookId(), request.quantity());
    }

    @PatchMapping("/items/{itemId}")
    public CartResponse updateQuantity(@PathVariable int itemId, @Valid @RequestBody CartUpdateRequest request) {
        return cart.updateQuantity(currentUser.id(), itemId, request.quantity());
    }

    @DeleteMapping("/items/{itemId}")
    public CartResponse remove(@PathVariable int itemId) {
        return cart.remove(currentUser.id(), itemId);
    }
}
