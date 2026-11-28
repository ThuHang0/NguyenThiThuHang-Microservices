package com.example.product_service.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.example.product_service.entity.Category;
import com.example.product_service.repository.CategoryRepository;

@Service
public class CategoryService {

    private final CategoryRepository repository;

    public CategoryService(CategoryRepository repository) {
        this.repository = repository;
    }

    public List<Category> getAll() {
        return repository.findAll();
    }

    public Category getById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Không tìm thấy danh mục " + id));
    }

    public Category create(Category input) {
        Category category = new Category();
        category.setName(input.getName());
        category.setDescription(input.getDescription());
        return repository.save(category);
    }

    @Transactional
    public Category update(Long id, Category input) {
        Category category = getById(id);
        category.setName(input.getName());
        category.setDescription(input.getDescription());
        return repository.save(category);
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(getById(id));
    }
}