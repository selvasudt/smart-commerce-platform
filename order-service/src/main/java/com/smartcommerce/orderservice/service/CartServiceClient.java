package com.smartcommerce.orderservice.service;

import com.smartcommerce.common.dto.ApiResponse;
import com.smartcommerce.common.dto.CartDTOs.CartResponse;
import com.smartcommerce.common.exception.ServiceUnavailableException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * REST client for Cart Service with circuit breaker.
 */
@Component
public class CartServiceClient {

    private static final Logger log = LoggerFactory.getLogger(CartServiceClient.class);

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${services.cart.url:http://cart-service:8084}")
    private String cartServiceUrl;

    public CartServiceClient(ObjectMapper objectMapper) {
        this.restTemplate = new RestTemplate();
        this.objectMapper = objectMapper;
    }

    @CircuitBreaker(name = "cart-service", fallbackMethod = "getCartFallback")
    @Retry(name = "cart-service")
    public CartResponse getCart(String authToken) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("Authorization", authToken);
            HttpEntity<Void> entity = new HttpEntity<>(headers);

            ResponseEntity<java.util.Map> response = restTemplate.exchange(
                    cartServiceUrl + "/api/v1/cart",
                    HttpMethod.GET, entity, java.util.Map.class);

            if (response.getBody() != null && response.getBody().containsKey("data")) {
                String dataJson = objectMapper.writeValueAsString(response.getBody().get("data"));
                return objectMapper.readValue(dataJson, CartResponse.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Failed to fetch cart: {}", e.getMessage());
            throw new ServiceUnavailableException("cart-service", e);
        }
    }

    @CircuitBreaker(name = "cart-service", fallbackMethod = "clearCartFallback")
    public void clearCart(String authToken) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("Authorization", authToken);
            HttpEntity<Void> entity = new HttpEntity<>(headers);

            restTemplate.exchange(cartServiceUrl + "/api/v1/cart",
                    HttpMethod.DELETE, entity, Void.class);
        } catch (Exception e) {
            log.warn("Failed to clear cart: {}", e.getMessage());
        }
    }

    @SuppressWarnings("unused")
    private CartResponse getCartFallback(String authToken, Throwable t) {
        log.warn("Cart service circuit breaker fallback: {}", t.getMessage());
        throw new ServiceUnavailableException("cart-service", t);
    }

    @SuppressWarnings("unused")
    private void clearCartFallback(String authToken, Throwable t) {
        log.warn("Cart clear fallback: {}", t.getMessage());
    }
}
