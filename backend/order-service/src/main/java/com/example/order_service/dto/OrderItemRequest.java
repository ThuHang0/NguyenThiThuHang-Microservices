package com.example.order_service.dto;

import jakarta.validation.constraints.*;

public record OrderItemRequest(
        @NotNull(message = "Phải chọn sản phẩm")
        @Positive
        Long productId,

        @NotNull(message = "Phải nhập số lượng")
        @Min(value = 1, message = "Số lượng phải lớn hơn 0")
        @Max(value = 1000, message = "Số lượng tối đa là 1000")
        Integer quantity
) {}