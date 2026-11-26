package com.bookworm.controller;

import com.bookworm.dto.PageResponse;
import com.bookworm.dto.ReviewDto.ReviewRequest;
import com.bookworm.dto.ReviewDto.ReviewResponse;
import com.bookworm.security.CurrentUser;
import com.bookworm.service.ReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/books/{bookId}/reviews")
@CrossOrigin(origins = "*")
@Validated
@Tag(name = "Reviews")
public class ReviewController {

    private final ReviewService reviews;
    private final CurrentUser currentUser;

    public ReviewController(ReviewService reviews, CurrentUser currentUser) {
        this.reviews = reviews;
        this.currentUser = currentUser;
    }

    @GetMapping
    @Operation(security = {})
    public PageResponse<ReviewResponse> list(@PathVariable int bookId,
                                             @RequestParam(defaultValue = "0") @Min(0) int page,
                                             @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return reviews.list(bookId, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse submit(@PathVariable int bookId, @Valid @RequestBody ReviewRequest request) {
        return reviews.submit(currentUser.requireRegistered(), bookId, request);
    }
}
