package com.smartcommerce.gateway.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.Map;

@RestController
public class FallbackController {

    @GetMapping(value = "/fallback/catalog", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<Map<String, Object>> catalogFallback() {
        return Mono.just(buildFallbackResponse("Catalog Service"));
    }

    @GetMapping(value = "/fallback/search", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<Map<String, Object>> searchFallback() {
        return Mono.just(buildFallbackResponse("Search Service"));
    }

    @GetMapping(value = "/fallback/cart", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<Map<String, Object>> cartFallback() {
        return Mono.just(buildFallbackResponse("Cart Service"));
    }

    @GetMapping(value = "/fallback/order", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<Map<String, Object>> orderFallback() {
        return Mono.just(buildFallbackResponse("Order Service"));
    }

    @GetMapping(value = "/fallback/user", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<Map<String, Object>> userFallback() {
        return Mono.just(buildFallbackResponse("User Service"));
    }

    private Map<String, Object> buildFallbackResponse(String serviceName) {
        return Map.of(
                "success", false,
                "error", Map.of(
                        "status", HttpStatus.SERVICE_UNAVAILABLE.value(),
                        "code", "SERVICE_UNAVAILABLE",
                        "message", serviceName + " is currently unavailable. Please try again later."
                )
        );
    }
}
