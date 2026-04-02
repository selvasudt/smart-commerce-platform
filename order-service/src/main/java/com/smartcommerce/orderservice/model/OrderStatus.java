package com.smartcommerce.orderservice.model;

public enum OrderStatus {
    CREATED,
    PROCESSING,
    PAYMENT_PENDING,
    PAYMENT_SUCCESS,
    PAYMENT_FAILED,
    COMPLETED,
    FAILED,
    CANCELLED
}
