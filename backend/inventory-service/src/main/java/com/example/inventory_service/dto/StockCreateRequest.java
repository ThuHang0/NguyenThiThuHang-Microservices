package com.example.inventory_service.dto;

import jakarta.validation.constraints.*;
public record StockCreateRequest(@NotNull @Positive Long productId, @NotNull @Min(0) Integer onHand,
                                 @NotNull Boolean active) {}
