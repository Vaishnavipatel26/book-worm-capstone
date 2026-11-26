package com.bookworm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bookworm.entity.Address;
import com.bookworm.entity.Author;
import com.bookworm.entity.Book;
import com.bookworm.entity.BookFormat;
import com.bookworm.entity.CartItem;
import com.bookworm.entity.Role;
import com.bookworm.entity.User;
import com.bookworm.exception.ApiException;
import java.math.BigDecimal;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.springframework.http.HttpStatus;

/** Small builders and assertions shared by the unit tests. No Spring context or database is involved. */
public final class TestData {

    private TestData() {
    }

    public static User user(int id, Role role, int giftPoints) {
        User user = new User();
        user.setId(id);
        user.setFirstName("Ada");
        user.setLastName("Lovelace");
        user.setEmail("ada@example.com");
        user.setPasswordHash("stored-hash");
        user.setRole(role);
        user.setGiftPoints(giftPoints);
        return user;
    }

    public static Author author(int id, String name) {
        Author author = new Author();
        author.setId(id);
        author.setName(name);
        return author;
    }

    public static Book book(int id, String title, String price, BookFormat format) {
        Book book = new Book();
        book.setId(id);
        book.setTitle(title);
        book.setCategory("Mystery");
        book.setPrice(new BigDecimal(price));
        book.setFormat(format);
        book.setAuthor(author(100 + id, "Author " + id));
        return book;
    }

    public static CartItem cartItem(int id, User user, Book book, int quantity) {
        CartItem item = new CartItem();
        item.setId(id);
        item.setUser(user);
        item.setBook(book);
        item.setQuantity(quantity);
        return item;
    }

    public static Address address(int id, User user) {
        Address address = new Address();
        address.setId(id);
        address.setUser(user);
        address.setFirstName("Ada");
        address.setLastName("Lovelace");
        address.setAddressLine("12 Analytical St");
        address.setCity("Pune");
        address.setState("MH");
        address.setPin("411001");
        address.setCountry("India");
        return address;
    }

    /** Asserts that the call fails with an {@link ApiException} carrying the given HTTP status and error code. */
    public static void assertApiError(ThrowingCallable call, HttpStatus status, String code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(status);
            assertThat(e.getCode()).isEqualTo(code);
        });
    }
}
