package com.example.inventory_service.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public record StockResultMessage(
        @NotNull @Positive Long orderId,
        @NotNull @Pattern(regexp="DEDUCT|RESTORE") String operation,
        @NotNull @Pattern(regexp="DEDUCTED|RELEASED|REJECTED") String result,
        @Size(max=300) String reason,
        @NotEmpty @Size(max=100) List<@NotNull @Valid Item> items) {
    public record Item(@NotNull @Positive Long productId, @NotNull @Min(1) @Max(1000) Integer quantity) {}
}
