package com.example.product_service.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import com.example.product_service.entity.ProductImage;
public interface ProductImageRepository extends JpaRepository<ProductImage, Long> { boolean existsByProductId(Long id); }
