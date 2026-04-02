package com.smartcommerce.searchservice.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcommerce.common.config.KafkaTopicConfig;
import com.smartcommerce.common.event.ProductEvent;
import com.smartcommerce.common.util.EmbeddingGenerator;
import com.smartcommerce.searchservice.repository.SearchRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.DltStrategy;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;

@Component
public class ProductEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(ProductEventConsumer.class);

    private final SearchRepository searchRepository;
    private final ObjectMapper objectMapper;

    public ProductEventConsumer(SearchRepository searchRepository, ObjectMapper objectMapper) {
        this.searchRepository = searchRepository;
        this.objectMapper = objectMapper;
    }

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 1000, multiplier = 2),
            dltStrategy = DltStrategy.FAIL_ON_ERROR,
            dltTopicSuffix = "-dlq"
    )
    @KafkaListener(topics = KafkaTopicConfig.PRODUCT_EVENTS_TOPIC,
                   groupId = "search-service-group")
    public void handleProductEvent(String message) {
        try {
            ProductEvent event = objectMapper.readValue(message, ProductEvent.class);

            if (event.getTraceId() != null) {
                MDC.put("traceId", event.getTraceId());
            }

            log.info("Received product event: type={} productId={}", event.getEventType(), event.getProductId());

            switch (ProductEvent.Type.valueOf(event.getEventType())) {
                case CREATED, UPDATED -> indexProduct(event);
                case DELETED -> {
                    searchRepository.deleteProductEmbedding(event.getProductId());
                    log.info("Deleted product embedding: productId={}", event.getProductId());
                }
            }

        } catch (Exception e) {
            log.error("Failed to process product event: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to process product event", e);
        } finally {
            MDC.remove("traceId");
        }
    }

    private void indexProduct(ProductEvent event) {
        // Generate searchable text
        String searchText = String.join(" ",
                event.getName(),
                event.getDescription() != null ? event.getDescription() : "",
                event.getCategoryName() != null ? event.getCategoryName() : "",
                event.getTags() != null ? String.join(" ", event.getTags()) : "");

        // Generate embedding from product text
        float[] embedding = EmbeddingGenerator.generateEmbedding(searchText);

        String tagsStr = event.getTags() != null ? String.join(",", event.getTags()) : "";

        searchRepository.upsertProductEmbedding(
                event.getProductId(),
                event.getName(),
                event.getDescription(),
                event.getCategoryName(),
                event.getPrice(),
                tagsStr,
                embedding);

        log.info("Indexed product: productId={} name={}", event.getProductId(), event.getName());
    }
}
