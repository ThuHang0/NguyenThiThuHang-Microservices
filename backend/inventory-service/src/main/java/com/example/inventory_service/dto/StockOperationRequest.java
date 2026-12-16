package com.example.inventory_service.dto;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
public record StockOperationRequest(@NotEmpty @Size(max = 100) List<@NotNull @Valid StockLine> items) {}
