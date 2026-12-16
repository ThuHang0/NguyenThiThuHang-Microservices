package com.example.inventory_service.controller;

import java.util.List;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import com.example.inventory_service.dto.*;
import com.example.inventory_service.service.InventoryService;

@RestController
@RequestMapping("/api/stock-items")
public class InventoryController {
    private final InventoryService service;
    public InventoryController(InventoryService service) { this.service = service; }
    @GetMapping
    public StockPageResponse list(@RequestParam(required = false) List<Long> productIds,
            @RequestParam(required = false) Boolean active, @RequestParam(required = false) Boolean lowStock,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return service.list(productIds, active, lowStock, page, size);
    }
    @GetMapping("/{productId}")
    public StockResponse get(@PathVariable Long productId) { return service.get(productId); }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public StockResponse create(@Valid @RequestBody StockCreateRequest body) { return service.create(body); }
    @PutMapping("/{productId}")
    public StockResponse update(@PathVariable Long productId, @Valid @RequestBody StockUpdateRequest body) { return service.update(productId, body); }
    @DeleteMapping("/{productId}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long productId) { service.deactivate(productId); }
}
