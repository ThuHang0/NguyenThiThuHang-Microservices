package com.example.product_service.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "processed_stock_orders")
public class ProcessedStockOrder {

    @Id
    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(nullable = false)
    private LocalDateTime processedAt;

    protected ProcessedStockOrder() {
    }

    public ProcessedStockOrder(Long orderId) {
        this.orderId = orderId;
        this.processedAt = LocalDateTime.now();
    }

    public Long getOrderId() {
        return orderId;
    }

    public LocalDateTime getProcessedAt() {
        return processedAt;
    }
}
