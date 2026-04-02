package com.smartcommerce.common.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

/**
 * Mock embedding generator for products.
 * Generates deterministic 384-dimensional vectors from text content using hash-based approach.
 * In production, this would be replaced by a real ML embedding model (e.g., sentence-transformers).
 */
public class EmbeddingGenerator {

    private static final int EMBEDDING_DIMENSION = 384;

    /**
     * Generate a mock embedding vector from text.
     * The vector is deterministic — same input always produces same output.
     */
    public static float[] generateEmbedding(String text) {
        if (text == null || text.isBlank()) {
            return new float[EMBEDDING_DIMENSION];
        }

        float[] embedding = new float[EMBEDDING_DIMENSION];
        try {
            // Generate SHA-256 hash and expand to fill 384 dimensions
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String normalizedText = text.toLowerCase().trim();

            // Use multiple hash rounds to fill all dimensions
            for (int round = 0; round < (EMBEDDING_DIMENSION / 32) + 1; round++) {
                String input = normalizedText + "::" + round;
                byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
                for (int i = 0; i < hash.length && (round * 32 + i) < EMBEDDING_DIMENSION; i++) {
                    // Map byte [-128, 127] to float [-1.0, 1.0]
                    embedding[round * 32 + i] = (hash[i] & 0xFF) / 127.5f - 1.0f;
                }
            }

            // L2 normalize the vector
            float norm = 0;
            for (float v : embedding) {
                norm += v * v;
            }
            norm = (float) Math.sqrt(norm);
            if (norm > 0) {
                for (int i = 0; i < embedding.length; i++) {
                    embedding[i] /= norm;
                }
            }

        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }

        return embedding;
    }

    /**
     * Compute cosine similarity between two vectors.
     */
    public static double cosineSimilarity(float[] a, float[] b) {
        if (a.length != b.length) {
            throw new IllegalArgumentException("Vectors must have same dimension");
        }
        double dotProduct = 0, normA = 0, normB = 0;
        for (int i = 0; i < a.length; i++) {
            dotProduct += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        return dotProduct / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    /**
     * Convert float array to PostgreSQL vector string format.
     */
    public static String toVectorString(float[] embedding) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < embedding.length; i++) {
            if (i > 0) sb.append(",");
            sb.append(String.format("%.8f", embedding[i]));
        }
        sb.append("]");
        return sb.toString();
    }

    public static int getDimension() {
        return EMBEDDING_DIMENSION;
    }
}
