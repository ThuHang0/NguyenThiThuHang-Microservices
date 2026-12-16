package com.example.product_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;

import com.example.product_service.entity.ProcessedStockOrder;

public interface ProcessedStockOrderRepository
        extends JpaRepository<ProcessedStockOrder, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from ProcessedStockOrder o where o.orderId = :orderId")
    Optional<ProcessedStockOrder> findByIdForUpdate(@Param("orderId") Long orderId);
}
