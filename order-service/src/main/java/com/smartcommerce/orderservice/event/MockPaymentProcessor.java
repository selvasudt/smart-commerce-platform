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
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Random;
import java.util.concurrent.CompletableFuture;

/**
 * Mock Payment Processor.
 * Consumes OrderCreated events and simulates payment processing.
 * 90% success rate, 10% failure rate.
 * Publishes result to payment-events topic.
 */
@Component
public class MockPaymentProcessor {

    private static final Logger log = LoggerFactory.getLogger(MockPaymentProcessor.class);
    private static final Random random = new Random();

    private final OrderService orderService;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public MockPaymentProcessor(OrderService orderService,
                                 KafkaTemplate<String, String> kafkaTemplate,
                                 ObjectMapper objectMapper) {
        this.orderService = orderService;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = KafkaTopicConfig.ORDER_EVENTS_TOPIC,
                   groupId = "payment-processor-group")
    public void processPayment(String message) {
        try {
            OrderEvent event = objectMapper.readValue(message, OrderEvent.class);

            if (!"CREATED".equals(event.getEventType())) {
                return; // Only process CREATED events
            }

            if (event.getTraceId() != null) {
                MDC.put("traceId", event.getTraceId());
            }

            log.info("[PAYMENT] Processing payment for order: {} amount: {}",
                    event.getOrderNumber(), event.getTotalAmount());

            // Update status to PROCESSING
            orderService.updateOrderStatus(event.getOrderId(), OrderStatus.PROCESSING,
                    "Payment processing initiated");
            orderService.updateOrderStatus(event.getOrderId(), OrderStatus.PAYMENT_PENDING,
                    "Payment pending");

            // Simulate payment processing with async delay
            CompletableFuture.runAsync(() -> {
                try {
                    // Simulate processing time (1-3 seconds)
                    Thread.sleep(1000 + random.nextInt(2000));

                    // 90% success rate
                    boolean success = random.nextInt(10) < 9;

                    OrderEvent paymentEvent = OrderEvent.builder()
                            .eventType(success ? OrderEvent.Type.PAYMENT_SUCCESS.name()
                                               : OrderEvent.Type.PAYMENT_FAILED.name())
                            .orderId(event.getOrderId())
                            .orderNumber(event.getOrderNumber())
                            .userId(event.getUserId())
                            .totalAmount(event.getTotalAmount())
                            .timestamp(Instant.now())
                            .traceId(event.getTraceId())
                            .build();

                    String payload = objectMapper.writeValueAsString(paymentEvent);
                    kafkaTemplate.send(KafkaTopicConfig.PAYMENT_EVENTS_TOPIC,
                                      String.valueOf(event.getOrderId()), payload);

                    log.info("[PAYMENT] Payment {} for order: {} ({})",
                            success ? "APPROVED" : "DECLINED",
                            event.getOrderNumber(),
                            event.getTotalAmount());

                } catch (Exception e) {
                    log.error("[PAYMENT] Payment processing failed: {}", e.getMessage(), e);
                }
            });

        } catch (Exception e) {
            log.error("[PAYMENT] Failed to process order event: {}", e.getMessage(), e);
        } finally {
            MDC.remove("traceId");
        }
    }
}
