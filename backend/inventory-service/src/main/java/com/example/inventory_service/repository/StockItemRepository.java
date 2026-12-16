package com.example.inventory_service.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import com.example.inventory_service.entity.StockItem;
public interface StockItemRepository extends JpaRepository<StockItem, Long>, JpaSpecificationExecutor<StockItem> {
    // FOR UPDATE dùng chung MySQL/MariaDB XAMPP và H2; tránh FOR UPDATE OF không được XAMPP hỗ trợ.
    @Query(value = "select * from stock_items where product_id = :id for update", nativeQuery = true)
    Optional<StockItem> findForUpdate(Long id);
}
