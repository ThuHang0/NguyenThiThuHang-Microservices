package com.example.order_service.dto;

import java.math.BigDecimal;

public record OrderResponse(
        Long id,
        BigDecimal totalAmount,
        String inventoryStatus,
        String inventoryError,
        java.time.LocalDateTime inventoryUpdatedAt,
        String paymentMethod,
        String paymentStatus,
        BigDecimal paidAmount,
        java.time.LocalDateTime paidAt,
        java.time.LocalDateTime completedAt,
        String status
) {}