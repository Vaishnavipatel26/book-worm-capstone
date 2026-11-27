package com.bookworm.controller;

import com.bookworm.dto.OrderDto.CreateOrderRequest;
import com.bookworm.dto.OrderDto.OrderResponse;
import com.bookworm.dto.OrderDto.ReorderResponse;
import com.bookworm.dto.PageResponse;
import com.bookworm.entity.OrderStatus;
import com.bookworm.security.CurrentUser;
import com.bookworm.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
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
@RequestMapping("/api/orders")
@CrossOrigin(origins = "*")
@Validated
@Tag(name = "Orders")
public class OrderController {

    private final OrderService orders;
    private final CurrentUser currentUser;

    public OrderController(OrderService orders, CurrentUser currentUser) {
        this.orders = orders;
        this.currentUser = currentUser;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an order from the cart",
            description = "total = subtotal - coupon discount + tax + delivery - gift point value. "
                    + "The order is CONFIRMED immediately; pay it with POST /api/payments/initiate and "
                    + "POST /api/payments/confirm.")
    public OrderResponse create(@Valid @RequestBody CreateOrderRequest request) {
        return orders.create(currentUser.requireRegistered(), request);
    }

    @GetMapping
    @Operation(summary = "Order history (newest first)")
    public PageResponse<OrderResponse> list(@RequestParam(required = false) OrderStatus status,
                                            @RequestParam(defaultValue = "0") @Min(0) int page,
                                            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return orders.list(currentUser.requireRegistered(), status, page, size);
    }

    @GetMapping("/{id}")
    public OrderResponse get(@PathVariable int id) {
        return orders.get(currentUser.requireRegistered(), id);
    }

    @PostMapping("/{id}/reorder")
    @Operation(summary = "Buy It Again", description = "Adds the books of a previous order to the cart.")
    public ReorderResponse reorder(@PathVariable int id) {
        return orders.reorder(currentUser.requireRegistered(), id);
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel an order",
            description = "Allowed only within 48 hours of placement and before the order ships. "
                    + "Otherwise returns 409.")
    public OrderResponse cancel(@PathVariable int id) {
        return orders.cancel(currentUser.requireRegistered(), id);
    }
}
