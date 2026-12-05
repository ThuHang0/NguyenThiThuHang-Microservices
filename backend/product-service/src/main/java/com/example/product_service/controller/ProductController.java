package com.example.product_service.controller;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import jakarta.validation.Valid;
import com.example.product_service.entity.Product;
import com.example.product_service.service.CatalogService;
@RestController @RequestMapping("/api/products")
public class ProductController {
 private final CatalogService service;
 public ProductController(CatalogService service) { this.service=service; }
 @GetMapping public List<Product> all() { return service.allProduct(); }
 @GetMapping("/{id}") public Product get(@PathVariable Long id) { return service.getProduct(id); }
 @PostMapping @ResponseStatus(HttpStatus.CREATED)
 public Product create(@Valid @RequestBody Product body) { return service.saveProduct(null,body); }
 @PutMapping("/{id}") public Product update(@PathVariable Long id,@Valid @RequestBody Product body) { return service.saveProduct(id,body); }
 @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
 public void delete(@PathVariable Long id) { service.deleteProduct(id); }
}
