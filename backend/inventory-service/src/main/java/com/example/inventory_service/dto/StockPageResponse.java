package com.example.inventory_service.dto;

import java.util.List;
public record StockPageResponse(List<StockResponse> content, int page, int size, long totalElements, int totalPages) {}
