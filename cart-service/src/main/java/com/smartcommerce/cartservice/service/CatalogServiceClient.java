package com.smartcommerce.cartservice.service;

import com.smartcommerce.common.dto.ApiResponse;
import com.smartcommerce.common.dto.ProductDTOs.ProductResponse;
import com.smartcommerce.common.exception.ServiceUnavailableException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;

/**
 * REST client for Catalog Service with circuit breaker and retry.
 */
@Component
public class CatalogServiceClient {

    private static final Logger log = LoggerFactory.getLogger(CatalogServiceClient.class);

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${services.catalog.url:http://catalog-service:8082}")
    private String catalogServiceUrl;

    public CatalogServiceClient(ObjectMapper objectMapper) {
        this.restTemplate = new RestTemplate();
        this.objectMapper = objectMapper;
    }

    @CircuitBreaker(name = "catalog-service", fallbackMethod = "getProductFallback")
    @Retry(name = "catalog-service")
    public ProductResponse getProduct(Long productId) {
        try {
            String url = catalogServiceUrl + "/api/v1/products/" + productId;
            @SuppressWarnings("unchecked")
            var response = restTemplate.getForObject(url, java.util.Map.class);
            if (response != null && response.containsKey("data")) {
                String dataJson = objectMapper.writeValueAsString(response.get("data"));
                return objectMapper.readValue(dataJson, ProductResponse.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Failed to fetch product {}: {}", productId, e.getMessage());
            throw new ServiceUnavailableException("catalog-service", e);
        }
    }

    @SuppressWarnings("unused")
    private ProductResponse getProductFallback(Long productId, Throwable t) {
        log.warn("Circuit breaker fallback for product {}: {}", productId, t.getMessage());
        return ProductResponse.builder()
                .id(productId)
                .name("Product #" + productId)
                .price(BigDecimal.ZERO)
                .description("Product details temporarily unavailable")
                .build();
    }
}
