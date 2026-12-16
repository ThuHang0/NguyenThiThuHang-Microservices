package com.example.inventory_service.entity;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import jakarta.persistence.*;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "processed_stock_orders")
public class StockReservation implements Persistable<Long> {
    @Transient private boolean newEntity = true;
    @Id @Column(name = "order_id") private Long orderId;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private ReservationStatus status;
    @Column(nullable = false) private LocalDateTime processedAt;
    @Column(nullable = false) private LocalDateTime updatedAt;
    @ElementCollection
    @CollectionTable(name = "processed_stock_order_items", joinColumns = @JoinColumn(name = "order_id"),
            foreignKey = @ForeignKey(name = "fk_stock_order_items_order"))
    @MapKeyColumn(name = "product_id") @Column(name = "quantity", nullable = false)
    private Map<Long, Integer> items = new HashMap<>();

    protected StockReservation() {}
    public StockReservation(Long orderId, ReservationStatus status, Map<Long, Integer> items) {
        this.orderId = orderId; this.items.putAll(items); this.status = status;
        processedAt = LocalDateTime.now(); updatedAt = processedAt;
    }
    public Long getOrderId() { return orderId; }
    @Override public Long getId() { return orderId; }
    @Override public boolean isNew() { return newEntity; }
    @PostLoad @PostPersist void markPersisted() { newEntity = false; }
    public ReservationStatus getStatus() { return status; }
    public Map<Long, Integer> getItems() { return items; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setStatus(ReservationStatus value) { status = value; updatedAt = LocalDateTime.now(); }
}
