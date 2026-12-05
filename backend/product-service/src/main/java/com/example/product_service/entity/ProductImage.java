package com.example.product_service.entity;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
@Entity
@Table(name = "product_images")
public class ProductImage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    public Long getId() { return id; }
    @NotNull @ManyToOne(optional=false) @JoinColumn(name="product_id", nullable=false)
    private Product product;
    public Product getProduct() { return product; }
    public void setProduct(Product value) { this.product = value; }
    @NotBlank @Size(max=1000) @Pattern(regexp="^(https?://|/)[^\\s]+$", message="URL ảnh phải bắt đầu bằng http://, https:// hoặc /") @Column(nullable=false, length=1000)
    private String imageUrl;
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String value) { this.imageUrl = value; }
    @Size(max=200)
    private String altText;
    public String getAltText() { return altText; }
    public void setAltText(String value) { this.altText = value; }
    @NotNull @Min(0) @Column(nullable=false)
    private Integer sortOrder = 0;
    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer value) { this.sortOrder = value; }

}
