package com.example.order_service.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderDetailResponse(
        Long id,
        Long customerId,
        Long addressId,
        String customerName,
        String phone,
        String address,
        String note,
        String inventoryStatus,
        String inventoryError,
        java.time.LocalDateTime inventoryUpdatedAt,
        String status,
        LocalDateTime createdAt,
        BigDecimal totalAmount,
        List<OrderItemResponse> items
) {}