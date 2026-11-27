package com.bookworm.service;

import static com.bookworm.TestData.assertApiError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bookworm.TestData;
import com.bookworm.config.PricingProperties;
import com.bookworm.dto.CartDto.CartResponse;
import com.bookworm.dto.OrderDto.CreateOrderRequest;
import com.bookworm.dto.OrderDto.OrderResponse;
import com.bookworm.dto.OrderDto.ReorderResponse;
import com.bookworm.dto.PageResponse;
import com.bookworm.entity.Address;
import com.bookworm.entity.Book;
import com.bookworm.entity.BookFormat;
import com.bookworm.entity.CartItem;
import com.bookworm.entity.Order;
import com.bookworm.entity.OrderItem;
import com.bookworm.entity.OrderPaymentStatus;
import com.bookworm.entity.OrderStatus;
import com.bookworm.entity.Payment;
import com.bookworm.entity.PaymentMethod;
import com.bookworm.entity.PaymentStatus;
import com.bookworm.entity.Role;
import com.bookworm.entity.User;
import com.bookworm.repository.AddressRepository;
import com.bookworm.repository.CartItemRepository;
import com.bookworm.repository.OrderRepository;
import com.bookworm.repository.PaymentRepository;
import com.bookworm.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

/**
 * Uses the real {@link PricingService} (configured like application.properties) so totals are verified end to end;
 * everything that would touch the database is mocked.
 * <p>
 * Note: the schema has no stock column, so there is no "out of stock" rule to test. The equivalent edge cases the
 * service does handle are an empty cart, a book that was removed from the catalogue (reorder skips it) and the
 * per-book quantity limit (see CartServiceTest).
 */
@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    private static final int USER_ID = 1;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 10, 10, 0);

    @Mock
    private OrderRepository orders;
    @Mock
    private CartItemRepository cart;
    @Mock
    private AddressRepository addresses;
    @Mock
    private UserRepository users;
    @Mock
    private PaymentRepository payments;
    @Mock
    private CartService cartService;

    private OrderService service;
    private User user;
    private Address address;

    @BeforeEach
    void setUp() {
        PricingProperties pricingProps = new PricingProperties(new BigDecimal("0.05"), new BigDecimal("40.00"),
                new BigDecimal("500.00"), new BigDecimal("1.00"), Map.of("WELCOME10", new BigDecimal("10")));
        Clock clock = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        service = new OrderService(orders, cart, addresses, users, payments, new PricingService(pricingProps),
                cartService, clock);
        user = TestData.user(USER_ID, Role.REGISTERED, 100);
        address = TestData.address(3, user);
    }

    private void stubCheckout(List<CartItem> items) {
        when(users.findForUpdateById(USER_ID)).thenReturn(Optional.of(user));
        when(addresses.findByIdAndUserId(3, USER_ID)).thenReturn(Optional.of(address));
        when(cart.findByUserIdOrderByIdAsc(USER_ID)).thenReturn(items);
    }

    private CartItem line(int id, String price, BookFormat format, int quantity) {
        return TestData.cartItem(id, user, TestData.book(id, "Book " + id, price, format), quantity);
    }

    private Order order(OrderStatus status, LocalDateTime createdAt) {
        Order order = new Order();
        order.setId(50);
        order.setUser(user);
        order.setAddress(address);
        order.setStatus(status);
        order.setCreatedAt(createdAt);
        order.setSubtotal(new BigDecimal("500.00"));
        order.setTax(new BigDecimal("25.00"));
        order.setDeliveryCharges(BigDecimal.ZERO);
        order.setDiscountAmount(BigDecimal.ZERO);
        order.setTotalAmount(new BigDecimal("525.00"));
        OrderItem item = new OrderItem();
        item.setBook(TestData.book(10, "The Hound", "250.00", BookFormat.PAPERBACK));
        item.setQuantity(2);
        item.setUnitPrice(new BigDecimal("250.00"));
        order.addItem(item);
        return order;
    }

    private Payment payment(Order order, PaymentStatus status) {
        Payment payment = new Payment();
        payment.setId(70);
        payment.setOrder(order);
        payment.setPaymentMethod(PaymentMethod.UPI);
        payment.setAmount(order.getTotalAmount());
        payment.setStatus(status);
        payment.setTransactionId("TXN-1");
        payment.setCreatedAt(NOW.minusHours(1));
        return payment;
    }

    // ------------------------------------------------------------------ create

    @Test
    @DisplayName("create: a paperback cart under the free-delivery threshold pays tax and delivery")
    void createChargesTaxAndDelivery() {
        stubCheckout(List.of(line(1, "100.00", BookFormat.PAPERBACK, 1)));

        OrderResponse response = service.create(USER_ID, new CreateOrderRequest(3, null, null));

        assertThat(response.status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(response.subtotal()).isEqualByComparingTo("100.00");
        assertThat(response.tax()).isEqualByComparingTo("5.00");
        assertThat(response.deliveryCharges()).isEqualByComparingTo("40.00");
        assertThat(response.discountAmount()).isEqualByComparingTo("0");
        assertThat(response.totalAmount()).isEqualByComparingTo("145.00");
        assertThat(response.items()).hasSize(1);
        assertThat(response.address().id()).isEqualTo(3);
        assertThat(response.payment()).isNull();
        assertThat(response.createdAt()).isEqualTo(NOW);
        assertThat(response.cancellableUntil()).isEqualTo(NOW.plusHours(48));
        assertThat(response.cancellable()).isTrue();
    }

    @Test
    @DisplayName("create: snapshots unit prices into order lines, saves the order and empties the cart")
    void createSnapshotsPricesAndClearsCart() {
        List<CartItem> items = List.of(line(1, "250.00", BookFormat.PAPERBACK, 2),
                line(2, "99.00", BookFormat.EBOOK, 1));
        stubCheckout(items);

        service.create(USER_ID, new CreateOrderRequest(3, null, null));

        ArgumentCaptor<Order> saved = ArgumentCaptor.forClass(Order.class);
        verify(orders).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getUser()).isSameAs(user);
        assertThat(saved.getValue().getAddress()).isSameAs(address);
        assertThat(saved.getValue().getItems()).hasSize(2);
        assertThat(saved.getValue().getItems().get(0).getUnitPrice()).isEqualByComparingTo("250.00");
        assertThat(saved.getValue().getItems().get(0).getQuantity()).isEqualTo(2);
        assertThat(saved.getValue().getItems().get(0).getOrder()).isSameAs(saved.getValue());
        verify(cart).deleteAll(items);
        verify(cart).flush();
    }

    @Test
    @DisplayName("create: a subtotal at the threshold ships free")
    void createFreeDeliveryAtThreshold() {
        stubCheckout(List.of(line(1, "250.00", BookFormat.HARDCOVER, 2)));

        OrderResponse response = service.create(USER_ID, new CreateOrderRequest(3, null, null));

        assertThat(response.deliveryCharges()).isEqualByComparingTo("0");
        assertThat(response.tax()).isEqualByComparingTo("25.00");
        assertThat(response.totalAmount()).isEqualByComparingTo("525.00");
    }

    @Test
    @DisplayName("create: an eBook-only cart has no delivery charge")
    void createEbookOnlyHasNoDelivery() {
        stubCheckout(List.of(line(1, "100.00", BookFormat.EBOOK, 1)));

        OrderResponse response = service.create(USER_ID, new CreateOrderRequest(3, null, null));

        assertThat(response.deliveryCharges()).isEqualByComparingTo("0");
        assertThat(response.totalAmount()).isEqualByComparingTo("105.00");
    }

    @Test
    @DisplayName("create: a valid coupon (case/space-insensitive) discounts the subtotal before tax")
    void createAppliesCoupon() {
        stubCheckout(List.of(line(1, "250.00", BookFormat.PAPERBACK, 2)));

        OrderResponse response = service.create(USER_ID, new CreateOrderRequest(3, "  welcome10 ", null));

        assertThat(response.couponCode()).isEqualTo("WELCOME10");
        assertThat(response.couponDiscount()).isEqualByComparingTo("50.00");
        assertThat(response.discountAmount()).isEqualByComparingTo("50.00");
        assertThat(response.tax()).isEqualByComparingTo("22.50");
        // The subtotal (500) reaches the free-delivery threshold, so no delivery charge: 500 - 50 + 22.50.
        assertThat(response.deliveryCharges()).isEqualByComparingTo("0");
        assertThat(response.totalAmount()).isEqualByComparingTo("472.50");
    }

    @Test
    @DisplayName("create: redeemed gift points reduce the total and are deducted from the user's balance")
    void createRedeemsGiftPoints() {
        stubCheckout(List.of(line(1, "250.00", BookFormat.PAPERBACK, 2)));

        OrderResponse response = service.create(USER_ID, new CreateOrderRequest(3, null, 30));

        assertThat(response.giftPointsRedeemed()).isEqualTo(30);
        assertThat(response.giftPointsDiscount()).isEqualByComparingTo("30.00");
        assertThat(response.totalAmount()).isEqualByComparingTo("495.00");
        assertThat(user.getGiftPoints()).isEqualTo(70);
    }

    @Test
    @DisplayName("create: asking for more gift points than owned is rejected with 422 and nothing is saved")
    void createRejectsInsufficientGiftPoints() {
        stubCheckout(List.of(line(1, "250.00", BookFormat.PAPERBACK, 2)));

        assertApiError(() -> service.create(USER_ID, new CreateOrderRequest(3, null, 101)),
                HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_GIFT_POINTS");

        verify(orders, never()).saveAndFlush(any(Order.class));
        verify(cart, never()).deleteAll(any());
        assertThat(user.getGiftPoints()).isEqualTo(100);
    }

    @Test
    @DisplayName("create: an unknown coupon is rejected with 422 INVALID_COUPON")
    void createRejectsInvalidCoupon() {
        stubCheckout(List.of(line(1, "250.00", BookFormat.PAPERBACK, 2)));

        assertApiError(() -> service.create(USER_ID, new CreateOrderRequest(3, "BOGUS", null)),
                HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_COUPON");

        verify(orders, never()).saveAndFlush(any(Order.class));
    }

    @Test
    @DisplayName("create: an empty cart is rejected with 422 EMPTY_CART and no order is created")
    void createRejectsEmptyCart() {
        stubCheckout(List.of());

        assertApiError(() -> service.create(USER_ID, new CreateOrderRequest(3, null, null)),
                HttpStatus.UNPROCESSABLE_ENTITY, "EMPTY_CART");

        verify(orders, never()).saveAndFlush(any(Order.class));
        verify(cart, never()).deleteAll(any());
    }

    @Test
    @DisplayName("create: an address that is not the user's (or does not exist) gives 404")
    void createRejectsForeignAddress() {
        when(users.findForUpdateById(USER_ID)).thenReturn(Optional.of(user));
        when(addresses.findByIdAndUserId(99, USER_ID)).thenReturn(Optional.empty());

        assertApiError(() -> service.create(USER_ID, new CreateOrderRequest(99, null, null)),
                HttpStatus.NOT_FOUND, "NOT_FOUND");

        verifyNoInteractions(cart);
        verify(orders, never()).saveAndFlush(any(Order.class));
    }

    @Test
    @DisplayName("create: a token whose user no longer exists gives 401")
    void createRejectsUnknownUser() {
        when(users.findForUpdateById(USER_ID)).thenReturn(Optional.empty());

        assertApiError(() -> service.create(USER_ID, new CreateOrderRequest(3, null, null)),
                HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");

        verifyNoInteractions(addresses, cart, orders);
    }

    // -------------------------------------------------------------- list / get

    @Test
    @DisplayName("list: without a status filter returns all of the user's orders with their latest payment")
    void listAllOrders() {
        Order order = order(OrderStatus.CONFIRMED, NOW.minusHours(2));
        Payment paid = payment(order, PaymentStatus.SUCCESS);
        when(orders.findByUserId(eq(USER_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(order), PageRequest.of(0, 20), 1));
        when(payments.findByOrderIdInOrderByIdAsc(List.of(50))).thenReturn(List.of(paid));

        PageResponse<OrderResponse> result = service.list(USER_ID, null, 0, 20);

        assertThat(result.totalElements()).isEqualTo(1);
        assertThat(result.content().get(0).payment().transactionId()).isEqualTo("TXN-1");
        assertThat(result.content().get(0).paymentStatus()).isEqualTo(OrderPaymentStatus.PENDING);
        verify(orders, never()).findByUserIdAndStatus(any(), any(), any());
    }

    @Test
    @DisplayName("list: a status filter uses the status query")
    void listFilteredByStatus() {
        when(orders.findByUserIdAndStatus(eq(USER_ID), eq(OrderStatus.SHIPPED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        PageResponse<OrderResponse> result = service.list(USER_ID, OrderStatus.SHIPPED, 0, 20);

        assertThat(result.content()).isEmpty();
        verifyNoInteractions(payments);
    }

    @Test
    @DisplayName("get: another user's or a missing order gives 404")
    void getUnknownOrder() {
        when(orders.findByIdAndUserId(50, USER_ID)).thenReturn(Optional.empty());

        assertApiError(() -> service.get(USER_ID, 50), HttpStatus.NOT_FOUND, "NOT_FOUND");
    }

    @Test
    @DisplayName("get: a placed order older than 48 hours is no longer cancellable")
    void getOldOrderIsNotCancellable() {
        Order old = order(OrderStatus.CONFIRMED, NOW.minusHours(49));
        when(orders.findByIdAndUserId(50, USER_ID)).thenReturn(Optional.of(old));
        when(payments.findByOrderIdOrderByIdAsc(50)).thenReturn(List.of());

        OrderResponse response = service.get(USER_ID, 50);

        assertThat(response.cancellable()).isFalse();
        assertThat(response.status()).isEqualTo(OrderStatus.CONFIRMED);
    }

    // ------------------------------------------------------------------ cancel

    @Test
    @DisplayName("cancel: a recent CONFIRMED order is cancelled and its successful payment refunded")
    void cancelRefundsPayment() {
        Order order = order(OrderStatus.CONFIRMED, NOW.minusHours(2));
        order.setPaymentStatus(OrderPaymentStatus.PAID);
        Payment paid = payment(order, PaymentStatus.SUCCESS);
        when(orders.findForUpdateByIdAndUserId(50, USER_ID)).thenReturn(Optional.of(order));
        when(payments.findByOrderIdOrderByIdAsc(50)).thenReturn(List.of(paid));

        OrderResponse response = service.cancel(USER_ID, 50);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(paid.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(response.paymentStatus()).isEqualTo(OrderPaymentStatus.REFUNDED);
        assertThat(response.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(response.cancellable()).isFalse();
        verify(orders).flush();
        verify(users, never()).findForUpdateById(any());
    }

    @Test
    @DisplayName("cancel: gift points redeemed on the order are returned to the user")
    void cancelRestoresGiftPoints() {
        Order order = order(OrderStatus.CONFIRMED, NOW.minusHours(2));
        // 50 coupon discount (WELCOME10 on 500) + 30 points = 80 stored discount.
        order.setCouponCode("WELCOME10");
        order.setDiscountAmount(new BigDecimal("80.00"));
        when(orders.findForUpdateByIdAndUserId(50, USER_ID)).thenReturn(Optional.of(order));
        when(payments.findByOrderIdOrderByIdAsc(50)).thenReturn(List.of());
        when(users.findForUpdateById(USER_ID)).thenReturn(Optional.of(user));

        service.cancel(USER_ID, 50);

        assertThat(user.getGiftPoints()).isEqualTo(130);
    }

    @Test
    @DisplayName("cancel: exactly 48 hours after placement is still allowed")
    void cancelAtTheEdgeOfTheWindow() {
        Order order = order(OrderStatus.CONFIRMED, NOW.minusHours(48));
        when(orders.findForUpdateByIdAndUserId(50, USER_ID)).thenReturn(Optional.of(order));
        when(payments.findByOrderIdOrderByIdAsc(50)).thenReturn(List.of());

        service.cancel(USER_ID, 50);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    @DisplayName("cancel: after the 48 hour window it is rejected with 409 CANCELLATION_WINDOW_EXPIRED")
    void cancelAfterWindow() {
        Order order = order(OrderStatus.CONFIRMED, NOW.minusHours(48).minusMinutes(1));
        when(orders.findForUpdateByIdAndUserId(50, USER_ID)).thenReturn(Optional.of(order));

        assertApiError(() -> service.cancel(USER_ID, 50), HttpStatus.CONFLICT, "CANCELLATION_WINDOW_EXPIRED");

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    @DisplayName("cancel: an already cancelled order gives 409 ALREADY_CANCELLED")
    void cancelTwice() {
        Order order = order(OrderStatus.CANCELLED, NOW.minusHours(2));
        when(orders.findForUpdateByIdAndUserId(50, USER_ID)).thenReturn(Optional.of(order));

        assertApiError(() -> service.cancel(USER_ID, 50), HttpStatus.CONFLICT, "ALREADY_CANCELLED");
    }

    @Test
    @DisplayName("cancel: shipped and delivered orders give 409 NOT_CANCELLABLE")
    void cancelShippedOrDelivered() {
        for (OrderStatus status : List.of(OrderStatus.SHIPPED, OrderStatus.DELIVERED)) {
            Order order = order(status, NOW.minusHours(2));
            when(orders.findForUpdateByIdAndUserId(50, USER_ID)).thenReturn(Optional.of(order));

            assertApiError(() -> service.cancel(USER_ID, 50), HttpStatus.CONFLICT, "NOT_CANCELLABLE");

            assertThat(order.getStatus()).isEqualTo(status);
        }
    }

    @Test
    @DisplayName("cancel: an unknown order gives 404")
    void cancelUnknownOrder() {
        when(orders.findForUpdateByIdAndUserId(50, USER_ID)).thenReturn(Optional.empty());

        assertApiError(() -> service.cancel(USER_ID, 50), HttpStatus.NOT_FOUND, "NOT_FOUND");
    }

    // ----------------------------------------------------------------- reorder

    @Test
    @DisplayName("reorder: re-adds every available book and counts books that no longer exist as skipped")
    void reorderSkipsRemovedBooks() {
        Order order = order(OrderStatus.DELIVERED, NOW.minusDays(30));
        Book kept = order.getItems().get(0).getBook();
        OrderItem removed = new OrderItem();
        removed.setBook(null);
        removed.setQuantity(1);
        removed.setUnitPrice(new BigDecimal("10.00"));
        order.addItem(removed);
        CartResponse cartAfter = CartResponse.from(List.of());
        when(orders.findByIdAndUserId(50, USER_ID)).thenReturn(Optional.of(order));
        when(cartService.get(USER_ID)).thenReturn(cartAfter);

        ReorderResponse response = service.reorder(USER_ID, 50);

        verify(cartService).addQuantityCapped(USER_ID, kept, 2);
        verify(cartService, times(1)).addQuantityCapped(anyInt(), any(Book.class), anyInt());
        assertThat(response.skippedItems()).isEqualTo(1);
        assertThat(response.cart()).isSameAs(cartAfter);
    }

    @Test
    @DisplayName("reorder: an unknown order gives 404 and the cart is untouched")
    void reorderUnknownOrder() {
        when(orders.findByIdAndUserId(50, USER_ID)).thenReturn(Optional.empty());

        assertApiError(() -> service.reorder(USER_ID, 50), HttpStatus.NOT_FOUND, "NOT_FOUND");

        verifyNoInteractions(cartService);
    }
}
