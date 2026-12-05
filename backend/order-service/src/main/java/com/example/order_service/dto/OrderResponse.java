package com.example.order_service.dto;

import java.math.BigDecimal;

public record OrderResponse(
        Long id,
        BigDecimal totalAmount,
        String status
) {}