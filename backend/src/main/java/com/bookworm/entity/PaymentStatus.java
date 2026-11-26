package com.bookworm.entity;

/** Mirrors the CHECK constraint on payments.status. */
public enum PaymentStatus {
    SUCCESS,
    FAILED,
    REFUNDED
}
