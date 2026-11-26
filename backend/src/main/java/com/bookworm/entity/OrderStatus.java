package com.bookworm.entity;

/** Mirrors the CHECK constraint on orders.status. */
public enum OrderStatus {
    CONFIRMED,
    SHIPPED,
    DELIVERED,
    CANCELLED
}
