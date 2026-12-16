package com.example.inventory_service.controller;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.example.inventory_service.dto.*;
import com.example.inventory_service.service.ReservationService;

@RestController
@RequestMapping("/api/stock-reservations")
public class ReservationController {
    private final ReservationService service;
    public ReservationController(ReservationService service) { this.service = service; }
    @GetMapping("/{orderId}")
    public ReservationResponse get(@PathVariable Long orderId) { return service.get(orderId); }
    @PostMapping
    public ResponseEntity<ReservationResponse> reserve(@Valid @RequestBody ReservationRequest body) {
        var r = service.reserve(body); return ResponseEntity.status(r.created() ? 201 : 200).body(r.body());
    }
    @PostMapping("/{orderId}/deduct")
    public ReservationResponse deduct(@PathVariable Long orderId, @Valid @RequestBody StockOperationRequest body) { return service.deduct(orderId, body); }
    @PostMapping("/{orderId}/release")
    public ReservationResponse release(@PathVariable Long orderId, @Valid @RequestBody StockOperationRequest body) { return service.release(orderId, body); }
}
