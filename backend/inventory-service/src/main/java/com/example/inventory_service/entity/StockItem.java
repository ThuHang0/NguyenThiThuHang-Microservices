package com.example.inventory_service.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.Check;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "stock_items")
@Check(constraints = "on_hand >= 0 and reserved >= 0 and reserved <= on_hand")
public class StockItem implements Persistable<Long> {
    @Transient private boolean newEntity = true;
    @Id @Column(name = "product_id")
    private Long productId;
    @Column(nullable = false) private int onHand;
    @Column(nullable = false) private int reserved;
    @Column(nullable = false) private boolean active;

    protected StockItem() {}
    public StockItem(Long productId, int onHand, boolean active) {
        this.productId = productId; this.onHand = onHand; this.active = active;
    }
    public Long getProductId() { return productId; }
    @Override public Long getId() { return productId; }
    @Override public boolean isNew() { return newEntity; }
    @PostLoad @PostPersist void markPersisted() { newEntity = false; }
    public int getOnHand() { return onHand; }
    public int getReserved() { return reserved; }
    public int getAvailable() { return onHand - reserved; }
    public boolean getActive() { return active; }
    public void setOnHand(int value) { onHand = value; }
    public void setReserved(int value) { reserved = value; }
    public void setActive(boolean value) { active = value; }
}
