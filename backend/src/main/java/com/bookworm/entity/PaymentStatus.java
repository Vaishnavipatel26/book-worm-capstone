package com.bookworm.entity;

/**
 * Mirrors the CHECK constraint on payments.status. A payment is INITIATED when the intent is created and becomes
 * SUCCESS or FAILED when it is confirmed. REFUNDED is set on a SUCCESS payment when its order is cancelled.
 */
public enum PaymentStatus {
    INITIATED,
    SUCCESS,
    FAILED,
    REFUNDED
}
