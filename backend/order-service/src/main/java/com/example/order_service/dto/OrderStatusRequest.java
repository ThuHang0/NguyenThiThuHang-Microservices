package com.example.order_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record OrderStatusRequest(
        @NotBlank(message = "Trạng thái không được để trống")
        @Pattern(
                regexp = "PENDING|CONFIRMED|SHIPPING|COMPLETED|CANCELLED",
                message = "Trạng thái không hợp lệ"
        )
        String status
) {}