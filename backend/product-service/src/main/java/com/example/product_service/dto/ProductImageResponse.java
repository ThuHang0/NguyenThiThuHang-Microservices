package com.example.product_service.dto;

public record ProductImageResponse(
        Long id,
        Long productId,
        String productName,
        String imageUrl,
        String altText,
        Integer sortOrder
) {}