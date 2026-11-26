package com.bookworm.entity;

/** Mirrors the CHECK constraint on payments.payment_method. */
public enum PaymentMethod {
    CREDIT_CARD,
    DEBIT_CARD,
    UPI,
    WALLET
}
