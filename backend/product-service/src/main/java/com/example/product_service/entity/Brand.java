package com.example.product_service.entity;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
@Entity
@Table(name = "brands")
public class Brand {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    @NotBlank @Size(max=100) @Column(nullable=false, length=100)
    private String name;
    public String getName() { return name; }
    public void setName(String value) { this.name = value; }
    @Size(max=255)
    private String description;
    public String getDescription() { return description; }
    public void setDescription(String value) { this.description = value; }

}
