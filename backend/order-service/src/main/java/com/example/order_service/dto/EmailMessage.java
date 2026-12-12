package com.example.order_service.dto;

import jakarta.validation.constraints.*;

public record EmailMessage(
        @NotNull(message = "Mã đơn hàng không được để trống")
        @Positive(message = "Mã đơn hàng phải lớn hơn 0")
        Long orderId,

        @NotBlank(message = "Email không được để trống")
        @Email(message = "Email không đúng định dạng")
        @Size(max = 254)
        String to,

        @NotBlank(message = "Tiêu đề không được để trống")
        @Size(max = 200)
        String subject,

        @NotBlank(message = "Nội dung không được để trống")
        @Size(max = 2000)
        String content
) {}