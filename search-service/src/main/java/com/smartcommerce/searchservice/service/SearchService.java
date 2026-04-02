package com.smartcommerce.searchservice.service;

import com.smartcommerce.common.dto.ProductDTOs.ProductSearchResult;
import com.smartcommerce.searchservice.repository.SearchRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SearchService {

    private static final Logger log = LoggerFactory.getLogger(SearchService.class);
    private final SearchRepository searchRepository;

    public SearchService(SearchRepository searchRepository) {
        this.searchRepository = searchRepository;
    }

    public List<ProductSearchResult> search(String query, String type, int limit) {
        long startTime = System.currentTimeMillis();
        List<ProductSearchResult> results;

        switch (type != null ? type.toLowerCase() : "hybrid") {
            case "semantic" -> {
                results = searchRepository.semanticSearch(query, limit);
                log.info("Semantic search for '{}': {} results in {}ms",
                        query, results.size(), System.currentTimeMillis() - startTime);
            }
            case "keyword" -> {
                results = searchRepository.keywordSearch(query, limit);
                log.info("Keyword search for '{}': {} results in {}ms",
                        query, results.size(), System.currentTimeMillis() - startTime);
            }
            default -> {
                results = searchRepository.hybridSearch(query, limit);
                log.info("Hybrid search for '{}': {} results in {}ms",
                        query, results.size(), System.currentTimeMillis() - startTime);
            }
        }

        return results;
    }

    public List<ProductSearchResult> getRecommendations(Long productId, int limit) {
        long startTime = System.currentTimeMillis();
        List<ProductSearchResult> results = searchRepository.findSimilarProducts(productId, limit);
        log.info("Recommendations for product {}: {} results in {}ms",
                productId, results.size(), System.currentTimeMillis() - startTime);
        return results;
    }
}
