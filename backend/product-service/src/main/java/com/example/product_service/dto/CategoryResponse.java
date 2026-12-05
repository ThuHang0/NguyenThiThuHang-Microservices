package com.example.product_service.dto;

public record CategoryResponse(
        Long id,
        String name,
        String description
) {}