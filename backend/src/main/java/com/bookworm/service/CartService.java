package com.bookworm.service;

import com.bookworm.dto.CartDto;
import com.bookworm.dto.CartDto.CartResponse;
import com.bookworm.entity.Book;
import com.bookworm.entity.CartItem;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.BookRepository;
import com.bookworm.repository.CartItemRepository;
import com.bookworm.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CartService {

    private final CartItemRepository cart;
    private final BookRepository books;
    private final UserRepository users;

    public CartService(CartItemRepository cart, BookRepository books, UserRepository users) {
        this.cart = cart;
        this.books = books;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public CartResponse get(int userId) {
        return CartResponse.from(cart.findByUserIdOrderByIdAsc(userId));
    }

    @Transactional
    public CartResponse add(int userId, int bookId, Integer quantity) {
        Book book = books.findById(bookId).orElseThrow(() -> ApiException.notFound("Book not found"));
        addQuantity(userId, book, quantity == null ? 1 : quantity);
        return get(userId);
    }

    /** Adds {@code quantity} of a book, merging with an existing line. Fails if the per-book limit is exceeded. */
    @Transactional
    public void addQuantity(int userId, Book book, int quantity) {
        addQuantity(userId, book, quantity, false);
    }

    /** Same as {@link #addQuantity(int, Book, int)} but silently caps at the per-book limit (used by reorder). */
    @Transactional
    public void addQuantityCapped(int userId, Book book, int quantity) {
        addQuantity(userId, book, quantity, true);
    }

    private void addQuantity(int userId, Book book, int quantity, boolean cap) {
        CartItem item = cart.findByUserIdAndBookId(userId, book.getId()).orElse(null);
        if (item == null) {
            item = new CartItem();
            item.setUser(users.getReferenceById(userId));
            item.setBook(book);
            item.setQuantity(0);
        }
        int total = item.getQuantity() + quantity;
        if (total > CartDto.MAX_QUANTITY) {
            if (!cap) {
                throw ApiException.conflict("QUANTITY_LIMIT",
                        "You can order at most " + CartDto.MAX_QUANTITY + " copies of a book");
            }
            total = CartDto.MAX_QUANTITY;
        }
        item.setQuantity(total);
        cart.saveAndFlush(item);
    }

    @Transactional
    public CartResponse updateQuantity(int userId, int itemId, int quantity) {
        CartItem item = cart.findByIdAndUserId(itemId, userId)
                .orElseThrow(() -> ApiException.notFound("Cart item not found"));
        item.setQuantity(quantity);
        cart.flush();
        return get(userId);
    }

    @Transactional
    public CartResponse remove(int userId, int itemId) {
        CartItem item = cart.findByIdAndUserId(itemId, userId)
                .orElseThrow(() -> ApiException.notFound("Cart item not found"));
        cart.delete(item);
        cart.flush();
        return get(userId);
    }
}
