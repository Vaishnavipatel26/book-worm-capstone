package com.bookworm.service;

import static com.bookworm.TestData.assertApiError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bookworm.TestData;
import com.bookworm.dto.CartDto;
import com.bookworm.dto.CartDto.CartResponse;
import com.bookworm.entity.Book;
import com.bookworm.entity.BookFormat;
import com.bookworm.entity.CartItem;
import com.bookworm.entity.Role;
import com.bookworm.entity.User;
import com.bookworm.repository.BookRepository;
import com.bookworm.repository.CartItemRepository;
import com.bookworm.repository.UserRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class CartServiceTest {

    private static final int USER_ID = 1;

    @Mock
    private CartItemRepository cart;
    @Mock
    private BookRepository books;
    @Mock
    private UserRepository users;

    private CartService service;
    private User user;
    private Book book;

    @BeforeEach
    void setUp() {
        service = new CartService(cart, books, users);
        user = TestData.user(USER_ID, Role.REGISTERED, 0);
        book = TestData.book(10, "The Hound", "250.00", BookFormat.PAPERBACK);
    }

    @Test
    @DisplayName("get: an empty cart has no items, a zero count and a zero subtotal")
    void getEmptyCart() {
        when(cart.findByUserIdOrderByIdAsc(USER_ID)).thenReturn(List.of());

        CartResponse response = service.get(USER_ID);

        assertThat(response.items()).isEmpty();
        assertThat(response.itemCount()).isZero();
        assertThat(response.subtotal()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("get: itemCount is the total quantity and subtotal is the sum of line totals")
    void getComputesTotals() {
        Book other = TestData.book(11, "Rebecca", "100.50", BookFormat.EBOOK);
        when(cart.findByUserIdOrderByIdAsc(USER_ID)).thenReturn(List.of(
                TestData.cartItem(1, user, book, 2), TestData.cartItem(2, user, other, 3)));

        CartResponse response = service.get(USER_ID);

        assertThat(response.items()).hasSize(2);
        assertThat(response.itemCount()).isEqualTo(5);
        assertThat(response.subtotal()).isEqualByComparingTo("801.50");
        assertThat(response.items().get(0).lineTotal()).isEqualByComparingTo("500.00");
    }

    @Test
    @DisplayName("add: a new book becomes a cart line and the quantity defaults to 1")
    void addNewBookDefaultsToQuantityOne() {
        when(books.findById(10)).thenReturn(Optional.of(book));
        when(cart.findByUserIdAndBookId(USER_ID, 10)).thenReturn(Optional.empty());
        when(users.getReferenceById(USER_ID)).thenReturn(user);
        when(cart.findByUserIdOrderByIdAsc(USER_ID)).thenReturn(List.of(TestData.cartItem(1, user, book, 1)));

        CartResponse response = service.add(USER_ID, 10, null);

        ArgumentCaptor<CartItem> saved = ArgumentCaptor.forClass(CartItem.class);
        verify(cart).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getBook()).isSameAs(book);
        assertThat(saved.getValue().getUser()).isSameAs(user);
        assertThat(saved.getValue().getQuantity()).isEqualTo(1);
        assertThat(response.itemCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("add: adding a book already in the cart merges the quantities")
    void addMergesWithExistingLine() {
        CartItem existing = TestData.cartItem(1, user, book, 2);
        when(books.findById(10)).thenReturn(Optional.of(book));
        when(cart.findByUserIdAndBookId(USER_ID, 10)).thenReturn(Optional.of(existing));
        when(cart.findByUserIdOrderByIdAsc(USER_ID)).thenReturn(List.of(existing));

        service.add(USER_ID, 10, 3);

        verify(cart).saveAndFlush(existing);
        assertThat(existing.getQuantity()).isEqualTo(5);
    }

    @Test
    @DisplayName("add: reaching exactly the per-book limit is allowed")
    void addUpToTheLimitIsAllowed() {
        CartItem existing = TestData.cartItem(1, user, book, CartDto.MAX_QUANTITY - 1);
        when(books.findById(10)).thenReturn(Optional.of(book));
        when(cart.findByUserIdAndBookId(USER_ID, 10)).thenReturn(Optional.of(existing));
        when(cart.findByUserIdOrderByIdAsc(USER_ID)).thenReturn(List.of(existing));

        service.add(USER_ID, 10, 1);

        assertThat(existing.getQuantity()).isEqualTo(CartDto.MAX_QUANTITY);
    }

    @Test
    @DisplayName("add: exceeding the per-book limit is rejected with 409 QUANTITY_LIMIT and nothing is saved")
    void addOverTheLimitIsRejected() {
        CartItem existing = TestData.cartItem(1, user, book, 15);
        when(books.findById(10)).thenReturn(Optional.of(book));
        when(cart.findByUserIdAndBookId(USER_ID, 10)).thenReturn(Optional.of(existing));

        assertApiError(() -> service.add(USER_ID, 10, 6), HttpStatus.CONFLICT, "QUANTITY_LIMIT");

        assertThat(existing.getQuantity()).isEqualTo(15);
        verify(cart, never()).saveAndFlush(any(CartItem.class));
    }

    @Test
    @DisplayName("add: a book that does not exist (or is no longer available) gives 404")
    void addUnknownBookIsNotFound() {
        when(books.findById(99)).thenReturn(Optional.empty());

        assertApiError(() -> service.add(USER_ID, 99, 1), HttpStatus.NOT_FOUND, "NOT_FOUND");

        verify(cart, never()).saveAndFlush(any(CartItem.class));
    }

    @Test
    @DisplayName("addQuantityCapped: silently caps at the per-book limit instead of failing (used by reorder)")
    void addQuantityCappedCapsAtLimit() {
        CartItem existing = TestData.cartItem(1, user, book, 18);
        when(cart.findByUserIdAndBookId(USER_ID, 10)).thenReturn(Optional.of(existing));

        service.addQuantityCapped(USER_ID, book, 10);

        assertThat(existing.getQuantity()).isEqualTo(CartDto.MAX_QUANTITY);
        verify(cart).saveAndFlush(existing);
    }

    @Test
    @DisplayName("updateQuantity: sets the new quantity on the user's own cart line")
    void updateQuantity() {
        CartItem item = TestData.cartItem(4, user, book, 1);
        when(cart.findByIdAndUserId(4, USER_ID)).thenReturn(Optional.of(item));
        when(cart.findByUserIdOrderByIdAsc(USER_ID)).thenReturn(List.of(item));

        CartResponse response = service.updateQuantity(USER_ID, 4, 7);

        assertThat(item.getQuantity()).isEqualTo(7);
        assertThat(response.itemCount()).isEqualTo(7);
        verify(cart).flush();
    }

    @Test
    @DisplayName("updateQuantity: another user's (or a missing) cart line gives 404")
    void updateQuantityOfUnknownItem() {
        when(cart.findByIdAndUserId(4, USER_ID)).thenReturn(Optional.empty());

        assertApiError(() -> service.updateQuantity(USER_ID, 4, 2), HttpStatus.NOT_FOUND, "NOT_FOUND");
    }

    @Test
    @DisplayName("remove: deletes the line and returns the (now empty) cart")
    void removeItem() {
        CartItem item = TestData.cartItem(4, user, book, 1);
        when(cart.findByIdAndUserId(4, USER_ID)).thenReturn(Optional.of(item));
        when(cart.findByUserIdOrderByIdAsc(USER_ID)).thenReturn(List.of());

        CartResponse response = service.remove(USER_ID, 4);

        verify(cart).delete(item);
        verify(cart).flush();
        assertThat(response.items()).isEmpty();
    }

    @Test
    @DisplayName("remove: an unknown cart line gives 404 and deletes nothing")
    void removeUnknownItem() {
        when(cart.findByIdAndUserId(4, USER_ID)).thenReturn(Optional.empty());

        assertApiError(() -> service.remove(USER_ID, 4), HttpStatus.NOT_FOUND, "NOT_FOUND");

        verify(cart, never()).delete(any(CartItem.class));
    }
}
