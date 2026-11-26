package com.bookworm.controller;

import static com.bookworm.controller.ControllerTestSupport.authenticateAs;
import static com.bookworm.controller.ControllerTestSupport.clearAuthentication;
import static com.bookworm.controller.ControllerTestSupport.mvc;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.TestData;
import com.bookworm.dto.CartDto.CartResponse;
import com.bookworm.entity.BookFormat;
import com.bookworm.entity.Role;
import com.bookworm.entity.User;
import com.bookworm.exception.ApiException;
import com.bookworm.security.CurrentUser;
import com.bookworm.service.CartService;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@ExtendWith(MockitoExtension.class)
class CartControllerTest {

    private static final int USER_ID = 1;

    @Mock
    private CartService cart;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvc(new CartController(cart, new CurrentUser()));
    }

    @AfterEach
    void tearDown() {
        clearAuthentication();
    }

    private static CartResponse cartWithOneBook(int quantity) {
        User user = TestData.user(USER_ID, Role.REGISTERED, 0);
        return CartResponse.from(List.of(TestData.cartItem(4, user,
                TestData.book(10, "The Hound", "250.00", BookFormat.PAPERBACK), quantity)));
    }

    @Test
    @DisplayName("GET /api/cart: an empty cart returns no items, itemCount 0 and subtotal 0")
    void getEmptyCart() throws Exception {
        authenticateAs(USER_ID, "REGISTERED");
        when(cart.get(USER_ID)).thenReturn(CartResponse.from(List.of()));

        mvc.perform(get("/api/cart"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.itemCount").value(0))
                .andExpect(jsonPath("$.subtotal").value(0));
    }

    @Test
    @DisplayName("GET /api/cart: guests can use the cart too")
    void guestsCanReadTheCart() throws Exception {
        authenticateAs(USER_ID, "GUEST");
        when(cart.get(USER_ID)).thenReturn(cartWithOneBook(2));

        mvc.perform(get("/api/cart"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemCount").value(2))
                .andExpect(jsonPath("$.subtotal").value(500.00))
                .andExpect(jsonPath("$.items[0].book.title").value("The Hound"))
                .andExpect(jsonPath("$.items[0].lineTotal").value(500.00));
    }

    @Test
    @DisplayName("GET /api/cart: without a token the response is 401")
    void unauthenticatedIsRejected() throws Exception {
        mvc.perform(get("/api/cart"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        verifyNoInteractions(cart);
    }

    @Test
    @DisplayName("POST /api/cart/items: 201 and the updated cart")
    void addItem() throws Exception {
        authenticateAs(USER_ID, "REGISTERED");
        when(cart.add(USER_ID, 10, 2)).thenReturn(cartWithOneBook(2));

        mvc.perform(post("/api/cart/items").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":10,\"quantity\":2}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.itemCount").value(2));
    }

    @Test
    @DisplayName("POST /api/cart/items: a missing bookId gives 400")
    void addItemWithoutBookId() throws Exception {
        authenticateAs(USER_ID, "REGISTERED");

        mvc.perform(post("/api/cart/items").contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[0].field").value("bookId"));

        verifyNoInteractions(cart);
    }

    @Test
    @DisplayName("POST /api/cart/items: quantity 0 and quantity above 20 give 400")
    void addItemWithInvalidQuantity() throws Exception {
        authenticateAs(USER_ID, "REGISTERED");

        for (int quantity : new int[] {0, 21}) {
            mvc.perform(post("/api/cart/items").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"bookId\":10,\"quantity\":" + quantity + "}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.details[0].field").value("quantity"));
        }
        verifyNoInteractions(cart);
    }

    @Test
    @DisplayName("POST /api/cart/items: an unknown book gives 404")
    void addUnknownBook() throws Exception {
        authenticateAs(USER_ID, "REGISTERED");
        when(cart.add(USER_ID, 99, 1)).thenThrow(ApiException.notFound("Book not found"));

        mvc.perform(post("/api/cart/items").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":99,\"quantity\":1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("POST /api/cart/items: exceeding the per-book limit gives 409 QUANTITY_LIMIT")
    void addOverTheLimit() throws Exception {
        authenticateAs(USER_ID, "REGISTERED");
        when(cart.add(USER_ID, 10, 20)).thenThrow(ApiException.conflict("QUANTITY_LIMIT", "limit"));

        mvc.perform(post("/api/cart/items").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":10,\"quantity\":20}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("QUANTITY_LIMIT"));
    }

    @Test
    @DisplayName("PATCH /api/cart/items/{id}: updates the quantity")
    void updateQuantity() throws Exception {
        authenticateAs(USER_ID, "REGISTERED");
        when(cart.updateQuantity(USER_ID, 4, 3)).thenReturn(cartWithOneBook(3));

        mvc.perform(patch("/api/cart/items/4").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemCount").value(3));
    }

    @Test
    @DisplayName("PATCH /api/cart/items/{id}: quantity 0 gives 400 and the service is never called")
    void updateQuantityToZero() throws Exception {
        authenticateAs(USER_ID, "REGISTERED");

        mvc.perform(patch("/api/cart/items/4").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":0}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(cart);
    }

    @Test
    @DisplayName("DELETE /api/cart/items/{id}: returns the remaining cart")
    void removeItem() throws Exception {
        authenticateAs(USER_ID, "REGISTERED");
        when(cart.remove(USER_ID, 4)).thenReturn(CartResponse.from(List.of()));

        mvc.perform(delete("/api/cart/items/4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemCount").value(0));
        verify(cart).remove(USER_ID, 4);
    }

    @Test
    @DisplayName("DELETE /api/cart/items/{id}: another user's line gives 404")
    void removeForeignItem() throws Exception {
        authenticateAs(USER_ID, "REGISTERED");
        when(cart.remove(USER_ID, 77)).thenThrow(ApiException.notFound("Cart item not found"));

        mvc.perform(delete("/api/cart/items/77"))
                .andExpect(status().isNotFound());
    }
}
