package com.smartcommerce.common.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderEvent implements Serializable {

    private String eventType; // CREATED, PAYMENT_PROCESSED, COMPLETED, FAILED
    private Long orderId;
    private String orderNumber;
    private Long userId;
    private BigDecimal totalAmount;
    private String status;
    private List<OrderItemDetail> items;
    private Instant timestamp;
    private String traceId;
    private String idempotencyKey;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrderItemDetail implements Serializable {
        private Long productId;
        private String productName;
        private BigDecimal unitPrice;
        private int quantity;
    }

    public enum Type {
        CREATED, PAYMENT_PROCESSING, PAYMENT_SUCCESS, PAYMENT_FAILED, COMPLETED, FAILED
    }
}
