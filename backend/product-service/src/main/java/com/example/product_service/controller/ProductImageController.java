package com.example.product_service.controller;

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

import com.example.product_service.entity.ProductImage;
import com.example.product_service.service.CatalogService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/product-images")
public class ProductImageController {
    private final CatalogService service;

    public ProductImageController(CatalogService service) {
        this.service = service;
    }

    @GetMapping
    public List<ProductImage> all() {
        return service.allProductImage();
    }

    @GetMapping("/{id}")
    public ProductImage get(@PathVariable Long id) {
        return service.getProductImage(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductImage create(@Valid @RequestBody ProductImage body) {
        return service.saveProductImage(null, body);
    }

    @PutMapping("/{id}")
    public ProductImage update(@PathVariable Long id, @Valid @RequestBody ProductImage body) {
        return service.saveProductImage(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.deleteProductImage(id);
    }
}
