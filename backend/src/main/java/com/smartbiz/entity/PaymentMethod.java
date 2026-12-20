package com.smartbiz.entity;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum PaymentMethod {
    CASH,
    CARD,
    UPI,
    BANK_TRANSFER;

    @JsonCreator
    public static PaymentMethod fromValue(String value) {
        if (value == null || value.isBlank()) {
            return CASH;
        }
        return PaymentMethod.valueOf(value.trim().toUpperCase());
    }
}
