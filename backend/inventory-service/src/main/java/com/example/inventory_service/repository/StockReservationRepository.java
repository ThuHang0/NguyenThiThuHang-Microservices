package com.example.inventory_service.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import com.example.inventory_service.entity.StockReservation;
public interface StockReservationRepository extends JpaRepository<StockReservation, Long> {
    @Query(value = "select * from processed_stock_orders where order_id = :id for update", nativeQuery = true)
    Optional<StockReservation> findForUpdate(Long id);
}
