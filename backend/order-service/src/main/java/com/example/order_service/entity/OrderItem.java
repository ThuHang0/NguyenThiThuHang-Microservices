package com.example.order_service.entity;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
@Entity
@Table(name = "order_items")
public class OrderItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    public Long getId() { return id; }
    @Column(nullable=false)
    @NotNull @Positive
    private Long productId;
    public Long getProductId() { return productId; }
    public void setProductId(Long value) { this.productId = value; }
    @org.hibernate.annotations.Nationalized
    @Column(nullable=false, length=150)
    @NotBlank @Size(max=150)
    private String productName;
    public String getProductName() { return productName; }
    public void setProductName(String value) { this.productName = value; }
    @Column(nullable=false, precision=15, scale=2)
    @NotNull @DecimalMin("0.01") @Digits(integer=13, fraction=2)
    private BigDecimal unitPrice;
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal value) { this.unitPrice = value; }
    @Column(nullable=false)
    @NotNull @Min(1) @Max(1000)
    private Integer quantity;
    public Integer getQuantity() { return quantity; }
    public void setQuantity(Integer value) { this.quantity = value; }
    @Transient public BigDecimal getSubtotal() { return unitPrice.multiply(BigDecimal.valueOf(quantity)); }
}
