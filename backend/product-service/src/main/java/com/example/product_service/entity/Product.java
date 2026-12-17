package com.example.product_service.entity;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
@Entity
@Table(name = "products")
public class Product {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    @NotBlank @Size(max=150) @Column(nullable=false, length=150)
    private String name;
    public String getName() { return name; }
    public void setName(String value) { this.name = value; }
    @NotBlank @Size(max=60) @Column(nullable=false, unique=true, length=60)
    private String sku;
    public String getSku() { return sku; }
    public void setSku(String value) { this.sku = value; }
    @NotNull @DecimalMin("0.01") @Digits(integer=13, fraction=2) @Column(nullable=false, precision=15, scale=2)
    private BigDecimal price;
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal value) { this.price = value; }
    @NotNull @Min(0) @Column(nullable=false, updatable=false)
    private Integer quantity = 0;
    public Integer getQuantity() { return quantity; }
    public void setQuantity(Integer value) { this.quantity = value; }
    @Size(max=4000) @Column(length=4000)
    private String description;
    public String getDescription() { return description; }
    public void setDescription(String value) { this.description = value; }
    @Size(max=2000) @Column(length=2000)
    private String specifications;
    public String getSpecifications() { return specifications; }
    public void setSpecifications(String value) { this.specifications = value; }
    @NotNull @Column(nullable=false)
    private Boolean active = true;
    public Boolean getActive() { return active; }
    public void setActive(Boolean value) { this.active = value; }
    @NotNull @ManyToOne(optional=false) @JoinColumn(name="category_id", nullable=false)
    private Category category;
    public Category getCategory() { return category; }
    public void setCategory(Category value) { this.category = value; }
    @NotNull @ManyToOne(optional=false) @JoinColumn(name="brand_id", nullable=false)
    private Brand brand;
    public Brand getBrand() { return brand; }
    public void setBrand(Brand value) { this.brand = value; }

}
