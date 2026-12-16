package com.example.inventory_service.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import com.example.inventory_service.entity.*;
public record ReservationResponse(Long orderId, ReservationStatus status, List<StockLine> items, LocalDateTime updatedAt) {
    public static ReservationResponse from(StockReservation r) {
        return new ReservationResponse(r.getOrderId(), r.getStatus(), r.getItems().entrySet().stream()
                .sorted(Map.Entry.comparingByKey()).map(e -> new StockLine(e.getKey(), e.getValue())).toList(), r.getUpdatedAt());
    }
}
