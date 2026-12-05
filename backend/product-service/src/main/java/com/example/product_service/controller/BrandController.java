package com.example.product_service.controller;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import jakarta.validation.Valid;
import com.example.product_service.entity.Brand;
import com.example.product_service.service.CatalogService;
@RestController @RequestMapping("/api/brands")
public class BrandController {
 private final CatalogService service;
 public BrandController(CatalogService service) { this.service=service; }
 @GetMapping public List<Brand> all() { return service.allBrand(); }
 @GetMapping("/{id}") public Brand get(@PathVariable Long id) { return service.getBrand(id); }
 @PostMapping @ResponseStatus(HttpStatus.CREATED)
 public Brand create(@Valid @RequestBody Brand body) { return service.saveBrand(null,body); }
 @PutMapping("/{id}") public Brand update(@PathVariable Long id,@Valid @RequestBody Brand body) { return service.saveBrand(id,body); }
 @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
 public void delete(@PathVariable Long id) { service.deleteBrand(id); }
}
