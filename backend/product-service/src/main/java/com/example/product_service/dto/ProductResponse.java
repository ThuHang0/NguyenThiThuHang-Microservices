package com.example.product_service.dto;

import java.math.BigDecimal;

public record ProductResponse(
        Long id,
        String name,
        BigDecimal price,
        Integer quantity,
        Boolean active,
        String sku,
        Long categoryId,
        Long brandId,
        String description,
        String specifications
) {}