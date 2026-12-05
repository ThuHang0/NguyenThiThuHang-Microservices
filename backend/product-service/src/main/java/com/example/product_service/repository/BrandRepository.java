package com.example.product_service.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import com.example.product_service.entity.Brand;
public interface BrandRepository extends JpaRepository<Brand, Long> {  }
