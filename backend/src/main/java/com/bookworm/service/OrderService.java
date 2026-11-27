package com.bookworm.service;

import com.bookworm.dto.AddressDto.AddressResponse;
import com.bookworm.dto.OrderDto.CreateOrderRequest;
import com.bookworm.dto.OrderDto.OrderItemResponse;
import com.bookworm.dto.OrderDto.OrderResponse;
import com.bookworm.dto.OrderDto.ReorderResponse;
import com.bookworm.dto.PageResponse;
import com.bookworm.dto.PaymentDto.PaymentResponse;
import com.bookworm.entity.Address;
import com.bookworm.entity.BookFormat;
import com.bookworm.entity.CartItem;
import com.bookworm.entity.Order;
import com.bookworm.entity.OrderItem;
import com.bookworm.entity.OrderPaymentStatus;
import com.bookworm.entity.OrderStatus;
import com.bookworm.entity.Payment;
import com.bookworm.entity.PaymentStatus;
import com.bookworm.entity.User;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.AddressRepository;
import com.bookworm.repository.CartItemRepository;
import com.bookworm.repository.OrderRepository;
import com.bookworm.repository.PaymentRepository;
import com.bookworm.repository.UserRepository;
import com.bookworm.service.PricingService.Quote;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    /** An order may be cancelled until this long after it was placed. */
    public static final Duration CANCELLATION_WINDOW = Duration.ofHours(48);

    private final OrderRepository orders;
    private final CartItemRepository cart;
    private final AddressRepository addresses;
    private final UserRepository users;
    private final PaymentRepository payments;
    private final PricingService pricing;
    private final CartService cartService;
    private final Clock clock;

    public OrderService(OrderRepository orders, CartItemRepository cart, AddressRepository addresses,
                        UserRepository users, PaymentRepository payments, PricingService pricing,
                        CartService cartService, Clock clock) {
        this.orders = orders;
        this.cart = cart;
        this.addresses = addresses;
        this.users = users;
        this.payments = payments;
        this.pricing = pricing;
        this.cartService = cartService;
        this.clock = clock;
    }

    /**
     * Turns the cart into an order: prices it (subtotal, coupon, tax, delivery, gift points), deducts the redeemed
     * points, snapshots unit prices into order_items and empties the cart - all in one transaction.
     */
    @Transactional
    public OrderResponse create(int userId, CreateOrderRequest request) {
        // Lock the user row so two concurrent checkouts cannot spend the same gift points twice.
        User user = users.findForUpdateById(userId)
                .orElseThrow(() -> ApiException.unauthorized("Authentication required"));
        Address address = addresses.findByIdAndUserId(request.addressId(), userId)
                .orElseThrow(() -> ApiException.notFound("Address not found"));
        List<CartItem> items = cart.findByUserIdOrderByIdAsc(userId);
        if (items.isEmpty()) {
            throw ApiException.unprocessable("EMPTY_CART", "Your cart is empty");
        }

        BigDecimal subtotal = items.stream()
                .map(i -> i.getBook().getPrice().multiply(BigDecimal.valueOf(i.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        boolean physical = items.stream().anyMatch(i -> i.getBook().getFormat() != BookFormat.EBOOK);
        int requestedPoints = request.giftPointsToRedeem() == null ? 0 : request.giftPointsToRedeem();
        String coupon = request.couponCode() == null || request.couponCode().isBlank() ? null
                : request.couponCode().trim().toUpperCase(Locale.ROOT);
        Quote quote = pricing.quote(subtotal, physical, coupon, requestedPoints, user.giftPointsBalance());

        Order order = new Order();
        order.setUser(user);
        order.setAddress(address);
        order.setSubtotal(quote.subtotal());
        order.setTax(quote.tax());
        order.setDeliveryCharges(quote.deliveryCharge());
        order.setDiscountAmount(quote.totalDiscount());
        order.setCouponCode(coupon);
        order.setTotalAmount(quote.totalAmount());
        order.setStatus(OrderStatus.CONFIRMED);
        order.setCreatedAt(LocalDateTime.now(clock));
        for (CartItem cartItem : items) {
            OrderItem line = new OrderItem();
            line.setBook(cartItem.getBook());
            line.setQuantity(cartItem.getQuantity());
            line.setUnitPrice(cartItem.getBook().getPrice());
            order.addItem(line);
        }
        orders.saveAndFlush(order);

        user.setGiftPoints(user.giftPointsBalance() - quote.giftPointsRedeemed());
        cart.deleteAll(items);
        cart.flush();

        return toResponse(order, List.of(), quote);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> list(int userId, OrderStatus status, int page, int size) {
        var pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), CatalogService.MAX_PAGE_SIZE),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        Page<Order> result = status == null ? orders.findByUserId(userId, pageable)
                : orders.findByUserIdAndStatus(userId, status, pageable);
        Map<Integer, List<Payment>> paymentsByOrder = result.isEmpty() ? Map.of()
                : payments.findByOrderIdInOrderByIdAsc(result.getContent().stream().map(Order::getId).toList())
                .stream().collect(Collectors.groupingBy(p -> p.getOrder().getId()));
        return PageResponse.of(result, o -> toResponse(o, paymentsByOrder.getOrDefault(o.getId(), List.of()), null));
    }

    @Transactional(readOnly = true)
    public OrderResponse get(int userId, int orderId) {
        Order order = orders.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> ApiException.notFound("Order not found"));
        return toResponse(order, payments.findByOrderIdOrderByIdAsc(orderId), null);
    }

    /** "Buy It Again": puts the order's books back in the cart (quantities capped at the per-book limit). */
    @Transactional
    public ReorderResponse reorder(int userId, int orderId) {
        Order order = orders.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> ApiException.notFound("Order not found"));
        int skipped = 0;
        for (OrderItem line : order.getItems()) {
            if (line.getBook() == null) {
                skipped++;
                continue;
            }
            cartService.addQuantityCapped(userId, line.getBook(), line.getQuantity());
        }
        return new ReorderResponse(cartService.get(userId), skipped);
    }

    /**
     * Cancels an order. Allowed only while the order is CONFIRMED and no more than 48 hours have passed since it was
     * placed. Successful payments are marked REFUNDED and redeemed gift points are returned to the user.
     */
    @Transactional
    public OrderResponse cancel(int userId, int orderId) {
        Order order = orders.findForUpdateByIdAndUserId(orderId, userId)
                .orElseThrow(() -> ApiException.notFound("Order not found"));
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw ApiException.conflict("ALREADY_CANCELLED", "This order is already cancelled");
        }
        if (order.getStatus() != OrderStatus.CONFIRMED) {
            throw ApiException.conflict("NOT_CANCELLABLE", "A shipped or delivered order cannot be cancelled");
        }
        if (!withinCancellationWindow(order)) {
            throw ApiException.conflict("CANCELLATION_WINDOW_EXPIRED",
                    "Orders can only be cancelled within 48 hours of placement");
        }

        order.setStatus(OrderStatus.CANCELLED);
        List<Payment> orderPayments = payments.findByOrderIdOrderByIdAsc(orderId);
        orderPayments.stream().filter(p -> p.getStatus() == PaymentStatus.SUCCESS)
                .forEach(p -> p.setStatus(PaymentStatus.REFUNDED));
        if (order.getPaymentStatus() == OrderPaymentStatus.PAID) {
            order.setPaymentStatus(OrderPaymentStatus.REFUNDED);
        }

        int restore = pricing.pointsToRestore(order.getSubtotal(), order.getCouponCode(), order.getDiscountAmount());
        if (restore > 0) {
            User user = users.findForUpdateById(userId)
                    .orElseThrow(() -> ApiException.unauthorized("Authentication required"));
            user.setGiftPoints(user.giftPointsBalance() + restore);
        }
        orders.flush();
        return toResponse(order, orderPayments, null);
    }

    /** True while {@code now <= createdAt + 48h}. */
    public boolean withinCancellationWindow(Order order) {
        return !LocalDateTime.now(clock).isAfter(order.getCreatedAt().plus(CANCELLATION_WINDOW));
    }

    private OrderResponse toResponse(Order order, Collection<Payment> orderPayments, Quote quote) {
        Payment latest = orderPayments.stream().reduce((first, second) -> second).orElse(null);
        Address address = order.getAddress();
        boolean cancellable = order.getStatus() == OrderStatus.CONFIRMED && withinCancellationWindow(order);
        List<OrderItemResponse> lines = order.getItems().stream().map(OrderItemResponse::from).toList();
        return new OrderResponse(order.getId(), order.getStatus(), lines, order.getSubtotal(), order.getTax(),
                order.getDeliveryCharges(), order.getDiscountAmount(), order.getCouponCode(),
                quote == null ? null : quote.couponDiscount(),
                quote == null ? null : quote.giftPointsRedeemed(),
                quote == null ? null : quote.giftPointsDiscount(),
                order.getTotalAmount(), address == null ? null : AddressResponse.from(address),
                order.getPaymentStatus(), latest == null ? null : PaymentResponse.from(latest), order.getCreatedAt(),
                order.getCreatedAt().plus(CANCELLATION_WINDOW), cancellable);
    }
}
