package com.example.product_service.entity;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import jakarta.persistence.*;

@Entity
@Table(name = "processed_stock_orders")
public class ProcessedStockOrder {

    @Id
    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(nullable = false)
    private LocalDateTime processedAt;

    // Giá trị mặc định hỗ trợ các bản ghi trừ kho đã tạo từ phiên bản trước.
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean deducted;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean cancelled;

    private LocalDateTime restoredAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "processed_stock_order_items",
            joinColumns = @JoinColumn(name = "order_id"))
    @MapKeyColumn(name = "product_id")
    @Column(name = "quantity", nullable = false)
    private Map<Long, Integer> items = new HashMap<>();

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

    public boolean isDeducted() { return deducted; }
    public boolean isCancelled() { return cancelled; }
    public LocalDateTime getRestoredAt() { return restoredAt; }
    public Map<Long, Integer> getItems() { return items; }

    public void markDeducted(Map<Long, Integer> quantities) {
        items.clear();
        items.putAll(quantities);
        deducted = true;
    }

    public void markCancelled() {
        cancelled = true;
        restoredAt = LocalDateTime.now();
    }
}
