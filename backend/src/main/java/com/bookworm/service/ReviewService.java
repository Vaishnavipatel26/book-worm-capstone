package com.bookworm.service;

import com.bookworm.dto.PageResponse;
import com.bookworm.dto.ReviewDto.ReviewRequest;
import com.bookworm.dto.ReviewDto.ReviewResponse;
import com.bookworm.entity.Review;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.BookRepository;
import com.bookworm.repository.ReviewRepository;
import com.bookworm.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {

    private final ReviewRepository reviews;
    private final BookRepository books;
    private final UserRepository users;

    public ReviewService(ReviewRepository reviews, BookRepository books, UserRepository users) {
        this.reviews = reviews;
        this.books = books;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public PageResponse<ReviewResponse> list(int bookId, int page, int size) {
        requireBook(bookId);
        var pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), CatalogService.MAX_PAGE_SIZE),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        return PageResponse.of(reviews.findByBookId(bookId, pageable), ReviewResponse::from);
    }

    @Transactional
    public ReviewResponse submit(int userId, int bookId, ReviewRequest request) {
        requireBook(bookId);
        if (reviews.existsByBookIdAndUserId(bookId, userId)) {
            throw ApiException.conflict("REVIEW_EXISTS", "You have already reviewed this book");
        }
        Review review = new Review();
        review.setBook(books.getReferenceById(bookId));
        review.setUser(users.getReferenceById(userId));
        review.setRating(request.rating());
        review.setComment(request.comment());
        return ReviewResponse.from(reviews.saveAndFlush(review));
    }

    private void requireBook(int bookId) {
        if (!books.existsById(bookId)) {
            throw ApiException.notFound("Book not found");
        }
    }
}
