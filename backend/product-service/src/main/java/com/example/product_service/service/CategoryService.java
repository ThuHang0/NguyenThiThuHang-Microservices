package com.example.product_service.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.example.product_service.dto.CategoryRequest;
import com.example.product_service.dto.CategoryResponse;
import com.example.product_service.entity.Category;
import com.example.product_service.repository.CategoryRepository;
import com.example.product_service.repository.ProductRepository;

@Service
@Transactional
public class CategoryService {

    private final CategoryRepository repository;
    private final ProductRepository products;

    public CategoryService(
            CategoryRepository repository,
            ProductRepository products) {

        this.repository = repository;
        this.products = products;
    }

    private CategoryResponse toResponse(Category category) {
        return new CategoryResponse(
                category.getId(),
                category.getName(),
                category.getDescription()
        );
    }

    public List<CategoryResponse> getAll() {
        return repository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // Dùng nội bộ khi gán danh mục cho sản phẩm.
    public Category getById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Không tìm thấy danh mục " + id
                ));
    }

    public CategoryResponse getDetail(Long id) {
        return toResponse(getById(id));
    }

    public CategoryResponse create(CategoryRequest input) {
        Category category = new Category();

        category.setName(input.name().trim());
        category.setDescription(input.description());

        return toResponse(repository.save(category));
    }

    public CategoryResponse update(Long id, CategoryRequest input) {
        Category category = getById(id);

        category.setName(input.name().trim());
        category.setDescription(input.description());

        return toResponse(repository.save(category));
    }

    public void delete(Long id) {
        Category category = getById(id);

        if (products.existsByCategoryId(id)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Danh mục đang có sản phẩm"
            );
        }

        repository.delete(category);
    }
}