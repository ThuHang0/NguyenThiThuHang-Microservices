package com.example.product_service.repository;



import org.springframework.data.jpa.repository.JpaRepository;

import com.example.product_service.entity.Product;

public interface ProductRepository extends JpaRepository<Product, Long> {

    boolean existsByCategoryId(Long id);

    boolean existsByBrandId(Long id);

}
