package com.example.inventory_service.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public record StockDeductionMessage(
        @NotNull
        @Positive
        Long orderId,

        @NotEmpty
        @Size(max = 100)
        List<@NotNull @Valid Item> items
) {
    public record Item(
            @NotNull
            @Positive
            Long productId,

            @NotNull
            @Min(1)
            @Max(1000)
            Integer quantity
    ) {}
}
