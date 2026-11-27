package com.bookworm.entity;

/** Mirrors the CHECK constraint on orders.payment_status. Independent of {@link OrderStatus} (fulfilment). */
public enum OrderPaymentStatus {
    PENDING,
    PAID,
    REFUNDED
}
