package com.bookworm.controller;

import com.bookworm.dto.PageResponse;
import com.bookworm.dto.WishlistDto.WishlistAddRequest;
import com.bookworm.dto.WishlistDto.WishlistItemResponse;
import com.bookworm.security.CurrentUser;
import com.bookworm.service.WishlistService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/wishlist")
@CrossOrigin(origins = "*")
@Validated
@Tag(name = "Wishlist")
public class WishlistController {

    private final WishlistService wishlist;
    private final CurrentUser currentUser;

    public WishlistController(WishlistService wishlist, CurrentUser currentUser) {
        this.wishlist = wishlist;
        this.currentUser = currentUser;
    }

    @GetMapping
    public PageResponse<WishlistItemResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                   @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return wishlist.list(currentUser.requireRegistered(), page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WishlistItemResponse add(@Valid @RequestBody WishlistAddRequest request) {
        return wishlist.add(currentUser.requireRegistered(), request.bookId());
    }

    @DeleteMapping("/{bookId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable int bookId) {
        wishlist.remove(currentUser.requireRegistered(), bookId);
    }
}
