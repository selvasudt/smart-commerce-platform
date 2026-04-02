package com.smartcommerce.catalogservice.service;

import com.smartcommerce.catalogservice.model.Category;
import com.smartcommerce.catalogservice.model.Product;
import com.smartcommerce.catalogservice.repository.CategoryRepository;
import com.smartcommerce.catalogservice.repository.ProductRepository;
import com.smartcommerce.common.config.KafkaTopicConfig;
import com.smartcommerce.common.dto.PagedResponse;
import com.smartcommerce.common.dto.ProductDTOs.*;
import com.smartcommerce.common.event.ProductEvent;
import com.smartcommerce.common.exception.DuplicateResourceException;
import com.smartcommerce.common.exception.ResourceNotFoundException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;

@Service
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public ProductService(ProductRepository productRepository,
                          CategoryRepository categoryRepository,
                          KafkaTemplate<String, String> kafkaTemplate,
                          ObjectMapper objectMapper) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ProductResponse createProduct(CreateProductRequest request) {
        if (request.getSku() != null && productRepository.existsBySku(request.getSku())) {
            throw new DuplicateResourceException("Product", "sku", request.getSku());
        }

        Category category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category", "id", request.getCategoryId()));

        Product product = Product.builder()
                .name(request.getName())
                .description(request.getDescription())
                .price(request.getPrice())
                .category(category)
                .tags(request.getTags() != null ? request.getTags() : new HashSet<>())
                .stockQuantity(request.getStockQuantity())
                .imageUrl(request.getImageUrl())
                .sku(request.getSku())
                .active(request.isActive())
                .build();

        product = productRepository.save(product);
        log.info("Product created: id={} name={}", product.getId(), product.getName());

        publishProductEvent(product, ProductEvent.Type.CREATED);
        return mapToResponse(product);
    }

    @Cacheable(value = "products", key = "#id")
    public ProductResponse getProductById(Long id) {
        Product product = productRepository.findByIdWithCategory(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "id", id));
        return mapToResponse(product);
    }

    public PagedResponse<ProductResponse> getProducts(int page, int size, String sortBy,
                                                        String sortDir, Long categoryId,
                                                        BigDecimal minPrice, BigDecimal maxPrice,
                                                        Boolean active, String search) {
        Sort sort = Sort.by(Sort.Direction.fromString(sortDir != null ? sortDir : "ASC"),
                           sortBy != null ? sortBy : "id");
        Pageable pageable = PageRequest.of(page, size, sort);

        Page<Product> productPage = productRepository.findWithFilters(
                categoryId, minPrice, maxPrice, active, search, pageable);

        return PagedResponse.of(
                productPage.getContent().stream().map(this::mapToResponse).toList(),
                page, size, productPage.getTotalElements());
    }

    @Transactional
    @CacheEvict(value = "products", key = "#id")
    public ProductResponse updateProduct(Long id, UpdateProductRequest request) {
        Product product = productRepository.findByIdWithCategory(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "id", id));

        if (request.getName() != null) product.setName(request.getName());
        if (request.getDescription() != null) product.setDescription(request.getDescription());
        if (request.getPrice() != null) product.setPrice(request.getPrice());
        if (request.getStockQuantity() != null) product.setStockQuantity(request.getStockQuantity());
        if (request.getImageUrl() != null) product.setImageUrl(request.getImageUrl());
        if (request.getSku() != null) product.setSku(request.getSku());
        if (request.getActive() != null) product.setActive(request.getActive());
        if (request.getTags() != null) product.setTags(request.getTags());

        if (request.getCategoryId() != null && !request.getCategoryId().equals(product.getCategory().getId())) {
            Category category = categoryRepository.findById(request.getCategoryId())
                    .orElseThrow(() -> new ResourceNotFoundException("Category", "id", request.getCategoryId()));
            product.setCategory(category);
        }

        product = productRepository.save(product);
        log.info("Product updated: id={}", id);

        publishProductEvent(product, ProductEvent.Type.UPDATED);
        return mapToResponse(product);
    }

    @Transactional
    @CacheEvict(value = "products", key = "#id")
    public void deleteProduct(Long id) {
        Product product = productRepository.findByIdWithCategory(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "id", id));
        productRepository.delete(product);
        log.info("Product deleted: id={}", id);

        publishProductEvent(product, ProductEvent.Type.DELETED);
    }

    private void publishProductEvent(Product product, ProductEvent.Type eventType) {
        try {
            ProductEvent event = ProductEvent.builder()
                    .eventType(eventType.name())
                    .productId(product.getId())
                    .name(product.getName())
                    .description(product.getDescription())
                    .price(product.getPrice())
                    .categoryName(product.getCategory().getName())
                    .tags(product.getTags())
                    .sku(product.getSku())
                    .active(product.isActive())
                    .timestamp(Instant.now())
                    .traceId(MDC.get("traceId"))
                    .build();

            String payload = objectMapper.writeValueAsString(event);
            kafkaTemplate.send(KafkaTopicConfig.PRODUCT_EVENTS_TOPIC,
                              String.valueOf(product.getId()), payload);
            log.info("Published product event: type={} productId={}", eventType, product.getId());
        } catch (Exception e) {
            log.error("Failed to publish product event: {}", e.getMessage(), e);
        }
    }

    private ProductResponse mapToResponse(Product product) {
        return ProductResponse.builder()
                .id(product.getId())
                .name(product.getName())
                .description(product.getDescription())
                .price(product.getPrice())
                .categoryId(product.getCategory().getId())
                .categoryName(product.getCategory().getName())
                .tags(product.getTags())
                .stockQuantity(product.getStockQuantity())
                .imageUrl(product.getImageUrl())
                .sku(product.getSku())
                .active(product.isActive())
                .createdAt(product.getCreatedAt())
                .updatedAt(product.getUpdatedAt())
                .build();
    }
}
