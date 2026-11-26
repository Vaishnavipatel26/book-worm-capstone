package com.bookworm.service;

import com.bookworm.dto.PageResponse;
import com.bookworm.dto.WishlistDto.WishlistItemResponse;
import com.bookworm.entity.Wishlist;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.BookRepository;
import com.bookworm.repository.UserRepository;
import com.bookworm.repository.WishlistRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WishlistService {

    private final WishlistRepository wishlist;
    private final BookRepository books;
    private final UserRepository users;

    public WishlistService(WishlistRepository wishlist, BookRepository books, UserRepository users) {
        this.wishlist = wishlist;
        this.books = books;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public PageResponse<WishlistItemResponse> list(int userId, int page, int size) {
        var pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), CatalogService.MAX_PAGE_SIZE),
                Sort.by(Sort.Order.desc("id")));
        return PageResponse.of(wishlist.findByUserId(userId, pageable), WishlistItemResponse::from);
    }

    @Transactional
    public WishlistItemResponse add(int userId, int bookId) {
        if (!books.existsById(bookId)) {
            throw ApiException.notFound("Book not found");
        }
        if (wishlist.existsByUserIdAndBookId(userId, bookId)) {
            throw ApiException.conflict("ALREADY_IN_WISHLIST", "Book is already in your wishlist");
        }
        Wishlist item = new Wishlist();
        item.setUser(users.getReferenceById(userId));
        item.setBook(books.getReferenceById(bookId));
        return WishlistItemResponse.from(wishlist.saveAndFlush(item));
    }

    @Transactional
    public void remove(int userId, int bookId) {
        Wishlist item = wishlist.findByUserIdAndBookId(userId, bookId)
                .orElseThrow(() -> ApiException.notFound("Book is not in your wishlist"));
        wishlist.delete(item);
    }
}
