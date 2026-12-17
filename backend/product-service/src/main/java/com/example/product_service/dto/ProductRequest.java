package com.example.product_service.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ProductRequest(
        @NotBlank(message = "Tên sản phẩm không được để trống")
        @Size(max = 150)
        String name,

        @NotBlank(message = "SKU không được để trống")
        @Size(max = 60)
        String sku,

        @NotNull(message = "Giá không được để trống")
        @DecimalMin(value = "0.01", message = "Giá phải lớn hơn 0")
        @Digits(integer = 13, fraction = 2)
        BigDecimal price,

        @Min(0)
        @jakarta.validation.constraints.Max(value = 0, message = "Quản lý số lượng tại Inventory Service")
        Integer quantity,

        @NotNull
        Boolean active,

        @NotNull(message = "Phải chọn danh mục")
        @Positive
        Long categoryId,

        @NotNull(message = "Phải chọn thương hiệu")
        @Positive
        Long brandId,

        @Size(max = 4000)
        String description,

        @Size(max = 2000)
        String specifications
) {}