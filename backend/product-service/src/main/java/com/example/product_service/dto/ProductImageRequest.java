package com.example.product_service.dto;

import jakarta.validation.constraints.*;

public record ProductImageRequest(
        @NotNull(message = "Phải chọn sản phẩm")
        @Positive(message = "Mã sản phẩm phải lớn hơn 0")
        Long productId,

        @NotBlank(message = "Đường dẫn ảnh không được để trống")
        @Size(max = 1000)
        @Pattern(
                regexp = "^(https?://|/)[^\\s]+$",
                message = "URL ảnh phải bắt đầu bằng http://, https:// hoặc /"
        )
        String imageUrl,

        @Size(max = 200, message = "Mô tả ảnh tối đa 200 ký tự")
        String altText,

        @NotNull(message = "Thứ tự ảnh không được để trống")
        @Min(value = 0, message = "Thứ tự ảnh không được âm")
        Integer sortOrder
) {}