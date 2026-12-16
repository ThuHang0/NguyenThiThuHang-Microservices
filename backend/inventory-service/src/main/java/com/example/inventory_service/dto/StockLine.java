package com.example.inventory_service.dto;

import jakarta.validation.constraints.*;
public record StockLine(@NotNull @Positive Long productId, @NotNull @Min(1) @Max(1000) Integer quantity) {}
