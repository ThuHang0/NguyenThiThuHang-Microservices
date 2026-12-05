package com.example.product_service.controller;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import jakarta.validation.Valid;
import com.example.product_service.entity.ProductImage;
import com.example.product_service.service.CatalogService;
@RestController @RequestMapping("/api/product-images")
public class ProductImageController {
 private final CatalogService service;
 public ProductImageController(CatalogService service) { this.service=service; }
 @GetMapping public List<ProductImage> all() { return service.allProductImage(); }
 @GetMapping("/{id}") public ProductImage get(@PathVariable Long id) { return service.getProductImage(id); }
 @PostMapping @ResponseStatus(HttpStatus.CREATED)
 public ProductImage create(@Valid @RequestBody ProductImage body) { return service.saveProductImage(null,body); }
 @PutMapping("/{id}") public ProductImage update(@PathVariable Long id,@Valid @RequestBody ProductImage body) { return service.saveProductImage(id,body); }
 @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
 public void delete(@PathVariable Long id) { service.deleteProductImage(id); }
}
