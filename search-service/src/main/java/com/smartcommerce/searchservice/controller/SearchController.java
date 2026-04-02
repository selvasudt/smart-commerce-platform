package com.smartcommerce.searchservice.controller;

import com.smartcommerce.common.dto.ApiResponse;
import com.smartcommerce.common.dto.ProductDTOs.ProductSearchResult;
import com.smartcommerce.searchservice.service.SearchService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/search")
public class SearchController {

    private final SearchService searchService;

    public SearchController(SearchService searchService) {
        this.searchService = searchService;
    }

    /**
     * Search products.
     * @param q     Search query
     * @param type  Search type: semantic, keyword, hybrid (default: hybrid)
     * @param limit Max results (default: 20)
     */
    @GetMapping
    public ResponseEntity<ApiResponse<List<ProductSearchResult>>> search(
            @RequestParam String q,
            @RequestParam(defaultValue = "hybrid") String type,
            @RequestParam(defaultValue = "20") int limit) {

        List<ProductSearchResult> results = searchService.search(q, type, limit);
        return ResponseEntity.ok(ApiResponse.success(results,
                String.format("Found %d results for '%s' using %s search", results.size(), q, type)));
    }

    /**
     * Get product recommendations based on similarity.
     */
    @GetMapping("/recommend/{productId}")
    public ResponseEntity<ApiResponse<List<ProductSearchResult>>> getRecommendations(
            @PathVariable Long productId,
            @RequestParam(defaultValue = "10") int limit) {

        List<ProductSearchResult> results = searchService.getRecommendations(productId, limit);
        return ResponseEntity.ok(ApiResponse.success(results,
                String.format("Found %d recommendations for product %d", results.size(), productId)));
    }
}
