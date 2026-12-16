package com.example.product_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.product_service.entity.ProcessedStockOrder;

public interface ProcessedStockOrderRepository
        extends JpaRepository<ProcessedStockOrder, Long> {
}
