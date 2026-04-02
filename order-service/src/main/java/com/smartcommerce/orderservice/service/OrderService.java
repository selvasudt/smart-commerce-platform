package com.smartcommerce.orderservice.service;

import com.smartcommerce.common.config.KafkaTopicConfig;
import com.smartcommerce.common.dto.CartDTOs.CartResponse;
import com.smartcommerce.common.dto.OrderDTOs.*;
import com.smartcommerce.common.dto.PagedResponse;
import com.smartcommerce.common.event.OrderEvent;
import com.smartcommerce.common.exception.ResourceNotFoundException;
import com.smartcommerce.orderservice.model.*;
import com.smartcommerce.orderservice.repository.OrderRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);
    private static final String IDEMPOTENCY_PREFIX = "idempotency:order:";

    private final OrderRepository orderRepository;
    private final CartServiceClient cartServiceClient;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public OrderService(OrderRepository orderRepository,
                        CartServiceClient cartServiceClient,
                        KafkaTemplate<String, String> kafkaTemplate,
                        StringRedisTemplate redisTemplate,
                        ObjectMapper objectMapper) {
        this.orderRepository = orderRepository;
        this.cartServiceClient = cartServiceClient;
        this.kafkaTemplate = kafkaTemplate;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public OrderResponse createOrder(Long userId, CreateOrderRequest request,
                                      String idempotencyKey, String authToken) {
        // Idempotency check
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            // Check Redis first
            String cachedOrderId = redisTemplate.opsForValue().get(IDEMPOTENCY_PREFIX + idempotencyKey);
            if (cachedOrderId != null) {
                log.info("Idempotent request detected, returning cached order: {}", cachedOrderId);
                Order existing = orderRepository.findByIdWithDetails(Long.parseLong(cachedOrderId))
                        .orElseThrow(() -> new ResourceNotFoundException("Order", "id", cachedOrderId));
                return mapToResponse(existing);
            }

            // Check DB
            var existingOrder = orderRepository.findByIdempotencyKey(idempotencyKey);
            if (existingOrder.isPresent()) {
                log.info("Idempotent request found in DB: {}", existingOrder.get().getOrderNumber());
                return mapToResponse(existingOrder.get());
            }
        }

        // Fetch cart
        CartResponse cart = cartServiceClient.getCart(authToken);
        if (cart == null || cart.getItems() == null || cart.getItems().isEmpty()) {
            throw new IllegalArgumentException("Cart is empty. Cannot create order.");
        }

        // Generate order number
        String orderNumber = "ORD-" + System.currentTimeMillis() + "-"
                + UUID.randomUUID().toString().substring(0, 4).toUpperCase();

        // Create order
        Order order = Order.builder()
                .orderNumber(orderNumber)
                .userId(userId)
                .status(OrderStatus.CREATED)
                .totalAmount(cart.getTotalAmount())
                .shippingAddress(request.getShippingAddress())
                .notes(request.getNotes())
                .idempotencyKey(idempotencyKey)
                .build();

        // Add order items from cart
        cart.getItems().forEach(cartItem -> {
            OrderItem orderItem = OrderItem.builder()
                    .productId(cartItem.getProductId())
                    .productName(cartItem.getProductName())
                    .unitPrice(cartItem.getUnitPrice())
                    .quantity(cartItem.getQuantity())
                    .subtotal(cartItem.getSubtotal())
                    .build();
            order.addItem(orderItem);
        });

        // Add initial status history
        order.addStatusHistory(OrderStatus.CREATED, "Order created");

        Order savedOrder = orderRepository.save(order);

        // Cache idempotency key
        if (idempotencyKey != null) {
            redisTemplate.opsForValue().set(
                    IDEMPOTENCY_PREFIX + idempotencyKey,
                    String.valueOf(savedOrder.getId()),
                    Duration.ofHours(24));
        }

        log.info("Order created: orderNumber={} userId={} total={}",
                orderNumber, userId, cart.getTotalAmount());

        // Publish OrderCreated event
        publishOrderEvent(savedOrder, OrderEvent.Type.CREATED);

        // Clear the cart
        cartServiceClient.clearCart(authToken);

        return mapToResponse(savedOrder);
    }

    public OrderResponse getOrder(Long orderId) {
        Order order = orderRepository.findByIdWithDetails(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", "id", orderId));
        return mapToResponse(order);
    }

    public PagedResponse<OrderResponse> getUserOrders(Long userId, int page, int size) {
        Page<Order> orderPage = orderRepository.findByUserIdOrderByCreatedAtDesc(
                userId, PageRequest.of(page, size));

        return PagedResponse.of(
                orderPage.getContent().stream().map(this::mapToResponse).toList(),
                page, size, orderPage.getTotalElements());
    }

    @Transactional
    public void updateOrderStatus(Long orderId, OrderStatus newStatus, String message) {
        Order order = orderRepository.findByIdWithDetails(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", "id", orderId));

        order.setStatus(newStatus);
        order.addStatusHistory(newStatus, message);
        orderRepository.save(order);

        log.info("Order status updated: orderId={} status={}", orderId, newStatus);
    }

    private void publishOrderEvent(Order order, OrderEvent.Type eventType) {
        try {
            OrderEvent event = OrderEvent.builder()
                    .eventType(eventType.name())
                    .orderId(order.getId())
                    .orderNumber(order.getOrderNumber())
                    .userId(order.getUserId())
                    .totalAmount(order.getTotalAmount())
                    .status(order.getStatus().name())
                    .items(order.getItems().stream()
                            .map(item -> OrderEvent.OrderItemDetail.builder()
                                    .productId(item.getProductId())
                                    .productName(item.getProductName())
                                    .unitPrice(item.getUnitPrice())
                                    .quantity(item.getQuantity())
                                    .build())
                            .collect(Collectors.toList()))
                    .timestamp(Instant.now())
                    .traceId(MDC.get("traceId"))
                    .idempotencyKey(order.getIdempotencyKey())
                    .build();

            String payload = objectMapper.writeValueAsString(event);
            kafkaTemplate.send(KafkaTopicConfig.ORDER_EVENTS_TOPIC,
                              String.valueOf(order.getId()), payload);

            log.info("Published order event: type={} orderId={}", eventType, order.getId());
        } catch (Exception e) {
            log.error("Failed to publish order event: {}", e.getMessage(), e);
        }
    }

    private OrderResponse mapToResponse(Order order) {
        return OrderResponse.builder()
                .id(order.getId())
                .orderNumber(order.getOrderNumber())
                .userId(order.getUserId())
                .status(order.getStatus().name())
                .totalAmount(order.getTotalAmount())
                .shippingAddress(order.getShippingAddress())
                .notes(order.getNotes())
                .items(order.getItems() != null ? order.getItems().stream()
                        .map(item -> OrderItemResponse.builder()
                                .productId(item.getProductId())
                                .productName(item.getProductName())
                                .unitPrice(item.getUnitPrice())
                                .quantity(item.getQuantity())
                                .subtotal(item.getSubtotal())
                                .build())
                        .toList() : null)
                .statusHistory(order.getStatusHistory() != null ? order.getStatusHistory().stream()
                        .map(h -> OrderStatusHistoryResponse.builder()
                                .status(h.getStatus().name())
                                .message(h.getMessage())
                                .timestamp(h.getCreatedAt())
                                .build())
                        .toList() : null)
                .createdAt(order.getCreatedAt())
                .updatedAt(order.getUpdatedAt())
                .build();
    }
}
