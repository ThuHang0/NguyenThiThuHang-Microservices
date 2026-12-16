package com.example.inventory_service.dto;

import com.example.inventory_service.entity.StockItem;
public record StockResponse(Long productId, int onHand, int reserved, int available, boolean active) {
    public static StockResponse from(StockItem s) {
        return new StockResponse(s.getProductId(), s.getOnHand(), s.getReserved(), s.getAvailable(), s.getActive());
    }
}
