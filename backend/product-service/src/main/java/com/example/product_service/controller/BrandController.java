package com.example.product_service.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.example.product_service.dto.BrandRequest;
import com.example.product_service.dto.BrandResponse;
import com.example.product_service.service.CatalogService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/brands")
public class BrandController {

    private final CatalogService service;

    public BrandController(CatalogService service) {
        this.service = service;
    }

    @GetMapping
    public List<BrandResponse> all() {
        return service.allBrand();
    }

    @GetMapping("/{id}")
    public BrandResponse get(@PathVariable Long id) {
        return service.getBrandDetail(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BrandResponse create(
            @Valid @RequestBody BrandRequest body) {

        return service.saveBrand(null, body);
    }

    @PutMapping("/{id}")
    public BrandResponse update(
            @PathVariable Long id,
            @Valid @RequestBody BrandRequest body) {

        return service.saveBrand(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.deleteBrand(id);
    }
}