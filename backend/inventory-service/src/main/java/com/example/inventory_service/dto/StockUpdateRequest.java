package com.example.inventory_service.dto;

import jakarta.validation.constraints.*;
public record StockUpdateRequest(@NotNull @Min(0) Integer onHand, @NotNull Boolean active) {}
