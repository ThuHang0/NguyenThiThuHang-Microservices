package com.example.order_service.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import com.example.order_service.dto.OrderDetailResponse;
import com.example.order_service.dto.ProductResponse;

import com.example.order_service.service.OrderService;
import com.example.order_service.dto.OrderRequest;
import com.example.order_service.dto.OrderResponse;
import org.springframework.web.bind.annotation.PatchMapping;
import com.example.order_service.dto.OrderStatusRequest;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderService service;

    public OrderController(OrderService service) {
        this.service = service;
    }

    @GetMapping
    public List<OrderDetailResponse> all() {
        return service.getAll();
    }

    @GetMapping("/product/{id}")
    public ProductResponse getProduct(@PathVariable Long id) {
        return service.getProduct(id);
    }

    @GetMapping("/{id}")
    public OrderDetailResponse get(@PathVariable Long id) {
        return service.getDetail(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse create(
            @Valid @RequestBody OrderRequest body) {

        return service.createOrder(body);
    }

    @PutMapping("/{id}")
    public OrderResponse update(
            @PathVariable Long id,
            @Valid @RequestBody OrderStatusRequest body) {

        return service.updateStatus(id, body.status());
    }

    @PatchMapping("/{id}/status")
    public OrderResponse updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody OrderStatusRequest body) {

        return service.updateStatus(id, body.status());
    }

    @PostMapping("/{id}/payment/cod")
    public OrderDetailResponse collectCod(@PathVariable Long id,
            @Valid @RequestBody com.example.order_service.dto.CodPaymentRequest body) {
        return service.collectCod(id, body);
    }

    @PostMapping("/{id}/inventory/retry")
    public OrderDetailResponse retryInventory(@PathVariable Long id) {
        return service.retryInventory(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
