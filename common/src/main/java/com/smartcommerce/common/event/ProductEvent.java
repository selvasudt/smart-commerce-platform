package com.smartcommerce.common.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductEvent implements Serializable {

    private String eventType; // CREATED, UPDATED, DELETED
    private Long productId;
    private String name;
    private String description;
    private BigDecimal price;
    private String categoryName;
    private Set<String> tags;
    private String sku;
    private boolean active;
    private Instant timestamp;
    private String traceId;

    public enum Type {
        CREATED, UPDATED, DELETED
    }
}
