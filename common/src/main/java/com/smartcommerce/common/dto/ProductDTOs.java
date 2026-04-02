package com.smartcommerce.common.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

public class ProductDTOs {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateProductRequest {
        @NotBlank(message = "Product name is required")
        @Size(min = 2, max = 200, message = "Name must be between 2 and 200 characters")
        private String name;

        @NotBlank(message = "Description is required")
        @Size(max = 5000, message = "Description must not exceed 5000 characters")
        private String description;

        @NotNull(message = "Price is required")
        @DecimalMin(value = "0.01", message = "Price must be at least 0.01")
        @Digits(integer = 10, fraction = 2, message = "Price format is invalid")
        private BigDecimal price;

        @NotNull(message = "Category ID is required")
        private Long categoryId;

        private Set<String> tags;

        @Min(value = 0, message = "Stock quantity cannot be negative")
        private int stockQuantity;

        private String imageUrl;
        private String sku;

        @Builder.Default
        private boolean active = true;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateProductRequest {
        @Size(min = 2, max = 200, message = "Name must be between 2 and 200 characters")
        private String name;

        @Size(max = 5000, message = "Description must not exceed 5000 characters")
        private String description;

        @DecimalMin(value = "0.01", message = "Price must be at least 0.01")
        @Digits(integer = 10, fraction = 2, message = "Price format is invalid")
        private BigDecimal price;

        private Long categoryId;
        private Set<String> tags;

        @Min(value = 0, message = "Stock quantity cannot be negative")
        private Integer stockQuantity;

        private String imageUrl;
        private String sku;
        private Boolean active;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class ProductResponse {
        private Long id;
        private String name;
        private String description;
        private BigDecimal price;
        private String categoryName;
        private Long categoryId;
        private Set<String> tags;
        private int stockQuantity;
        private String imageUrl;
        private String sku;
        private boolean active;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CategoryRequest {
        @NotBlank(message = "Category name is required")
        @Size(min = 2, max = 100)
        private String name;

        @Size(max = 500)
        private String description;

        private Long parentId;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class CategoryResponse {
        private Long id;
        private String name;
        private String description;
        private Long parentId;
        private String parentName;
        private List<CategoryResponse> children;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProductSearchResult {
        private Long productId;
        private String name;
        private String description;
        private BigDecimal price;
        private String categoryName;
        private double score;
        private String matchType;
    }
}
