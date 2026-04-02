package com.smartcommerce.searchservice.repository;

import com.smartcommerce.common.dto.ProductDTOs.ProductSearchResult;
import com.smartcommerce.common.util.EmbeddingGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/**
 * Repository for pgvector-based semantic and hybrid search.
 * Uses raw JDBC since JPA doesn't natively support vector types.
 */
@Repository
public class SearchRepository {

    private static final Logger log = LoggerFactory.getLogger(SearchRepository.class);
    private final JdbcTemplate jdbcTemplate;

    public SearchRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Initialize the search schema and tables.
     */
    public void initializeSchema() {
        jdbcTemplate.execute("CREATE EXTENSION IF NOT EXISTS vector");
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS search_service.product_embeddings (
                id BIGSERIAL PRIMARY KEY,
                product_id BIGINT UNIQUE NOT NULL,
                name VARCHAR(200) NOT NULL,
                description TEXT,
                category_name VARCHAR(100),
                price NUMERIC(12,2),
                tags TEXT,
                embedding vector(384),
                search_text TSVECTOR,
                created_at TIMESTAMP DEFAULT NOW(),
                updated_at TIMESTAMP DEFAULT NOW()
            )
        """);

        // Create HNSW index for fast approximate nearest neighbor search
        jdbcTemplate.execute("""
            CREATE INDEX IF NOT EXISTS idx_product_embedding_hnsw
            ON search_service.product_embeddings
            USING hnsw (embedding vector_cosine_ops)
            WITH (m = 16, ef_construction = 64)
        """);

        // Create GIN index for full-text search
        jdbcTemplate.execute("""
            CREATE INDEX IF NOT EXISTS idx_product_search_text
            ON search_service.product_embeddings
            USING gin (search_text)
        """);

        log.info("Search schema and indexes initialized");
    }

    /**
     * Upsert a product embedding.
     */
    public void upsertProductEmbedding(Long productId, String name, String description,
                                        String categoryName, BigDecimal price, String tags,
                                        float[] embedding) {
        String vectorStr = EmbeddingGenerator.toVectorString(embedding);
        String searchText = String.join(" ", name, description != null ? description : "",
                                         categoryName != null ? categoryName : "", tags != null ? tags : "");

        jdbcTemplate.update("""
            INSERT INTO search_service.product_embeddings
                (product_id, name, description, category_name, price, tags, embedding, search_text, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?::vector, to_tsvector('english', ?), NOW())
            ON CONFLICT (product_id) DO UPDATE SET
                name = EXCLUDED.name,
                description = EXCLUDED.description,
                category_name = EXCLUDED.category_name,
                price = EXCLUDED.price,
                tags = EXCLUDED.tags,
                embedding = EXCLUDED.embedding,
                search_text = EXCLUDED.search_text,
                updated_at = NOW()
        """, productId, name, description, categoryName, price, tags, vectorStr, searchText);
    }

    /**
     * Delete a product embedding.
     */
    public void deleteProductEmbedding(Long productId) {
        jdbcTemplate.update("DELETE FROM search_service.product_embeddings WHERE product_id = ?", productId);
    }

    /**
     * Semantic similarity search using cosine distance.
     */
    public List<ProductSearchResult> semanticSearch(String query, int limit) {
        float[] queryEmbedding = EmbeddingGenerator.generateEmbedding(query);
        String vectorStr = EmbeddingGenerator.toVectorString(queryEmbedding);

        return jdbcTemplate.query("""
            SELECT product_id, name, description, price, category_name,
                   1 - (embedding <=> ?::vector) AS score
            FROM search_service.product_embeddings
            ORDER BY embedding <=> ?::vector
            LIMIT ?
        """, new SearchResultRowMapper("semantic"), vectorStr, vectorStr, limit);
    }

    /**
     * Keyword search using PostgreSQL full-text search.
     */
    public List<ProductSearchResult> keywordSearch(String query, int limit) {
        return jdbcTemplate.query("""
            SELECT product_id, name, description, price, category_name,
                   ts_rank(search_text, plainto_tsquery('english', ?)) AS score
            FROM search_service.product_embeddings
            WHERE search_text @@ plainto_tsquery('english', ?)
            ORDER BY score DESC
            LIMIT ?
        """, new SearchResultRowMapper("keyword"), query, query, limit);
    }

    /**
     * Hybrid search: combines vector similarity and keyword relevance.
     * Uses a weighted combination (0.7 vector + 0.3 keyword).
     */
    public List<ProductSearchResult> hybridSearch(String query, int limit) {
        float[] queryEmbedding = EmbeddingGenerator.generateEmbedding(query);
        String vectorStr = EmbeddingGenerator.toVectorString(queryEmbedding);

        return jdbcTemplate.query("""
            SELECT product_id, name, description, price, category_name,
                   (0.7 * (1 - (embedding <=> ?::vector)) +
                    0.3 * COALESCE(ts_rank(search_text, plainto_tsquery('english', ?)), 0)) AS score
            FROM search_service.product_embeddings
            WHERE search_text @@ plainto_tsquery('english', ?)
               OR (embedding <=> ?::vector) < 0.8
            ORDER BY score DESC
            LIMIT ?
        """, new SearchResultRowMapper("hybrid"), vectorStr, query, query, vectorStr, limit);
    }

    /**
     * Find similar products by product ID (recommendation).
     */
    public List<ProductSearchResult> findSimilarProducts(Long productId, int limit) {
        return jdbcTemplate.query("""
            SELECT pe2.product_id, pe2.name, pe2.description, pe2.price, pe2.category_name,
                   1 - (pe1.embedding <=> pe2.embedding) AS score
            FROM search_service.product_embeddings pe1
            JOIN search_service.product_embeddings pe2 ON pe1.product_id != pe2.product_id
            WHERE pe1.product_id = ?
            ORDER BY pe1.embedding <=> pe2.embedding
            LIMIT ?
        """, new SearchResultRowMapper("recommendation"), productId, limit);
    }

    private static class SearchResultRowMapper implements RowMapper<ProductSearchResult> {
        private final String matchType;

        SearchResultRowMapper(String matchType) {
            this.matchType = matchType;
        }

        @Override
        public ProductSearchResult mapRow(ResultSet rs, int rowNum) throws SQLException {
            return ProductSearchResult.builder()
                    .productId(rs.getLong("product_id"))
                    .name(rs.getString("name"))
                    .description(rs.getString("description"))
                    .price(rs.getBigDecimal("price"))
                    .categoryName(rs.getString("category_name"))
                    .score(rs.getDouble("score"))
                    .matchType(matchType)
                    .build();
        }
    }
}
