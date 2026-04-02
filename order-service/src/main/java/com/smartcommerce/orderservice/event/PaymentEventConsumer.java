package com.smartcommerce.orderservice.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcommerce.common.config.KafkaTopicConfig;
import com.smartcommerce.common.event.OrderEvent;
import com.smartcommerce.orderservice.model.OrderStatus;
import com.smartcommerce.orderservice.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.DltStrategy;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;

/**
 * Consumes payment events and updates order status.
 */
@Component
public class PaymentEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventConsumer.class);

    private final OrderService orderService;
    private final ObjectMapper objectMapper;

    public PaymentEventConsumer(OrderService orderService, ObjectMapper objectMapper) {
        this.orderService = orderService;
        this.objectMapper = objectMapper;
    }

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 1000, multiplier = 2),
            dltStrategy = DltStrategy.FAIL_ON_ERROR,
            dltTopicSuffix = "-dlq"
    )
    @KafkaListener(topics = KafkaTopicConfig.PAYMENT_EVENTS_TOPIC,
                   groupId = "order-service-payment-group")
    public void handlePaymentEvent(String message) {
        try {
            OrderEvent event = objectMapper.readValue(message, OrderEvent.class);

            if (event.getTraceId() != null) {
                MDC.put("traceId", event.getTraceId());
            }

            log.info("Received payment event: type={} orderId={}", event.getEventType(), event.getOrderId());

            switch (OrderEvent.Type.valueOf(event.getEventType())) {
                case PAYMENT_SUCCESS -> {
                    orderService.updateOrderStatus(event.getOrderId(), OrderStatus.PAYMENT_SUCCESS,
                            "Payment processed successfully");
                    orderService.updateOrderStatus(event.getOrderId(), OrderStatus.COMPLETED,
                            "Order completed");
                    log.info("Order completed: orderId={}", event.getOrderId());
                }
                case PAYMENT_FAILED -> {
                    orderService.updateOrderStatus(event.getOrderId(), OrderStatus.PAYMENT_FAILED,
                            "Payment failed");
                    orderService.updateOrderStatus(event.getOrderId(), OrderStatus.FAILED,
                            "Order failed due to payment failure");
                    log.info("Order failed: orderId={}", event.getOrderId());
                }
                default -> log.warn("Unhandled payment event type: {}", event.getEventType());
            }

        } catch (Exception e) {
            log.error("Failed to process payment event: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to process payment event", e);
        } finally {
            MDC.remove("traceId");
        }
    }
}
