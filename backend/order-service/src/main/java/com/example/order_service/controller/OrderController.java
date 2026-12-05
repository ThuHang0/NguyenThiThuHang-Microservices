package com.example.order_service.controller;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import jakarta.validation.Valid;
import com.example.order_service.entity.Order;
import com.example.order_service.service.OrderService;

@RestController @RequestMapping("/api/orders")
public class OrderController {
    private final OrderService service;
    public OrderController(OrderService service) { this.service=service; }
    @GetMapping public List<Order> all() { return service.getAll(); }
    @GetMapping("/{id}") public Order get(@PathVariable Long id) { return service.getById(id); }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public Order create(@Valid @RequestBody Order body) { return service.save(null,body); }
    @PutMapping("/{id}") public Order update(@PathVariable Long id,@Valid @RequestBody Order body) { return service.save(id,body); }
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) { service.delete(id); }
}
