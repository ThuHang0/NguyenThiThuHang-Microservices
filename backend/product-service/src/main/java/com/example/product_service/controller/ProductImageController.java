package com.example.product_service.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.example.product_service.dto.ProductImageRequest;
import com.example.product_service.dto.ProductImageResponse;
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
    public List<ProductImageResponse> all() {
        return service.allProductImage();
    }

    @GetMapping("/{id}")
    public ProductImageResponse get(@PathVariable Long id) {
        return service.getProductImageDetail(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductImageResponse create(
            @Valid @RequestBody ProductImageRequest body) {

        return service.saveProductImage(null, body);
    }

    @PutMapping("/{id}")
    public ProductImageResponse update(
            @PathVariable Long id,
            @Valid @RequestBody ProductImageRequest body) {

        return service.saveProductImage(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.deleteProductImage(id);
    }
}