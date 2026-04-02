package com.smartcommerce.cartservice.service;

import com.smartcommerce.common.dto.CartDTOs.*;
import com.smartcommerce.common.dto.ProductDTOs.ProductResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class CartService {

    private static final Logger log = LoggerFactory.getLogger(CartService.class);
    private static final String CART_PREFIX = "cart:";
    private static final Duration CART_TTL = Duration.ofDays(30);

    private final StringRedisTemplate redisTemplate;
    private final CatalogServiceClient catalogClient;
    private final ObjectMapper objectMapper;

    public CartService(StringRedisTemplate redisTemplate,
                       CatalogServiceClient catalogClient,
                       ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.catalogClient = catalogClient;
        this.objectMapper = objectMapper;
    }

    public CartResponse getCart(Long userId) {
        String key = CART_PREFIX + userId;
        Map<Object, Object> cartData = redisTemplate.opsForHash().entries(key);

        if (cartData.isEmpty()) {
            return CartResponse.builder()
                    .userId(userId)
                    .items(Collections.emptyList())
                    .totalAmount(BigDecimal.ZERO)
                    .totalItems(0)
                    .build();
        }

        List<CartItemResponse> items = new ArrayList<>();
        BigDecimal totalAmount = BigDecimal.ZERO;
        int totalItems = 0;

        for (Map.Entry<Object, Object> entry : cartData.entrySet()) {
            try {
                Long productId = Long.parseLong(entry.getKey().toString());
                Map<String, Object> itemData = objectMapper.readValue(
                        entry.getValue().toString(), new TypeReference<>() {});

                int quantity = (Integer) itemData.get("quantity");
                String productName = (String) itemData.getOrDefault("productName", "Unknown");
                BigDecimal unitPrice = new BigDecimal(itemData.getOrDefault("unitPrice", "0").toString());
                BigDecimal subtotal = unitPrice.multiply(BigDecimal.valueOf(quantity));

                items.add(CartItemResponse.builder()
                        .productId(productId)
                        .productName(productName)
                        .unitPrice(unitPrice)
                        .quantity(quantity)
                        .subtotal(subtotal)
                        .build());

                totalAmount = totalAmount.add(subtotal);
                totalItems += quantity;
            } catch (Exception e) {
                log.warn("Failed to parse cart item: {}", e.getMessage());
            }
        }

        return CartResponse.builder()
                .userId(userId)
                .items(items)
                .totalAmount(totalAmount)
                .totalItems(totalItems)
                .build();
    }

    public CartResponse addToCart(Long userId, AddToCartRequest request) {
        String key = CART_PREFIX + userId;
        String productIdStr = String.valueOf(request.getProductId());

        // Fetch product details from catalog service (with circuit breaker)
        ProductResponse product = catalogClient.getProduct(request.getProductId());

        // Check if item already in cart
        Object existing = redisTemplate.opsForHash().get(key, productIdStr);
        int newQuantity = request.getQuantity();

        if (existing != null) {
            try {
                Map<String, Object> itemData = objectMapper.readValue(
                        existing.toString(), new TypeReference<>() {});
                newQuantity += (Integer) itemData.get("quantity");
            } catch (Exception e) {
                log.warn("Failed to parse existing cart item, replacing: {}", e.getMessage());
            }
        }

        Map<String, Object> itemData = Map.of(
                "quantity", newQuantity,
                "productName", product != null ? product.getName() : "Unknown Product",
                "unitPrice", product != null ? product.getPrice().toString() : "0"
        );

        try {
            redisTemplate.opsForHash().put(key, productIdStr, objectMapper.writeValueAsString(itemData));
            redisTemplate.expire(key, CART_TTL);
            log.info("Added to cart: userId={} productId={} quantity={}", userId, request.getProductId(), newQuantity);
        } catch (Exception e) {
            throw new RuntimeException("Failed to update cart", e);
        }

        return getCart(userId);
    }

    public CartResponse updateCartItem(Long userId, Long productId, UpdateCartItemRequest request) {
        String key = CART_PREFIX + userId;
        String productIdStr = String.valueOf(productId);

        Object existing = redisTemplate.opsForHash().get(key, productIdStr);
        if (existing == null) {
            throw new IllegalArgumentException("Product " + productId + " not found in cart");
        }

        try {
            Map<String, Object> itemData = objectMapper.readValue(
                    existing.toString(), new TypeReference<>() {});

            Map<String, Object> updatedData = new HashMap<>(itemData);
            updatedData.put("quantity", request.getQuantity());

            redisTemplate.opsForHash().put(key, productIdStr, objectMapper.writeValueAsString(updatedData));
            redisTemplate.expire(key, CART_TTL);
            log.info("Updated cart item: userId={} productId={} quantity={}", userId, productId, request.getQuantity());
        } catch (Exception e) {
            throw new RuntimeException("Failed to update cart item", e);
        }

        return getCart(userId);
    }

    public CartResponse removeFromCart(Long userId, Long productId) {
        String key = CART_PREFIX + userId;
        redisTemplate.opsForHash().delete(key, String.valueOf(productId));
        log.info("Removed from cart: userId={} productId={}", userId, productId);
        return getCart(userId);
    }

    public void clearCart(Long userId) {
        String key = CART_PREFIX + userId;
        redisTemplate.delete(key);
        log.info("Cart cleared: userId={}", userId);
    }
}
