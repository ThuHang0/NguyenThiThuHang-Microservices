package com.example.product_service.service;

import java.util.List;
import com.example.product_service.dto.BrandRequest;
import com.example.product_service.dto.BrandResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.example.product_service.dto.ProductRequest;
import com.example.product_service.dto.ProductResponse;
import com.example.product_service.entity.Brand;
import com.example.product_service.entity.Category;
import com.example.product_service.entity.Product;
import com.example.product_service.entity.ProductImage;
import com.example.product_service.exception.ResourceNotFoundException;
import com.example.product_service.repository.BrandRepository;
import com.example.product_service.repository.ProductImageRepository;
import com.example.product_service.repository.ProductRepository;
import com.example.product_service.dto.ProductImageRequest;
import com.example.product_service.dto.ProductImageResponse;

@Service
@Transactional
public class CatalogService {
    private final BrandRepository brands;
    private final ProductRepository products;
    private final ProductImageRepository images;
    private final CategoryService categories;

    public CatalogService(BrandRepository brands, ProductRepository products,
            ProductImageRepository images, CategoryService categories) {
        this.brands = brands;
        this.products = products;
        this.images = images;
        this.categories = categories;
    }

    private ResourceNotFoundException missing(String label, Long id) {
        return new ResourceNotFoundException(
                "Không tìm thấy " + label + " " + id);
    }

    private BrandResponse toBrandResponse(Brand brand) {
        return new BrandResponse(
                brand.getId(),
                brand.getName(),
                brand.getDescription());
    }

    public List<BrandResponse> allBrand() {
        return brands.findAll()
                .stream()
                .map(this::toBrandResponse)
                .toList();
    }

    // Dùng nội bộ khi gán thương hiệu cho sản phẩm.
    public Brand getBrand(Long id) {
        return brands.findById(id)
                .orElseThrow(() -> missing("thương hiệu", id));
    }

    public BrandResponse getBrandDetail(Long id) {
        return toBrandResponse(getBrand(id));
    }

    public BrandResponse saveBrand(Long id, BrandRequest input) {
        Brand brand = id == null ? new Brand() : getBrand(id);

        brand.setName(input.name().trim());
        brand.setDescription(input.description());

        return toBrandResponse(brands.save(brand));
    }

    public void deleteBrand(Long id) {
        Brand b = getBrand(id);
        if (products.existsByBrandId(id))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Thương hiệu đang có sản phẩm");
        brands.delete(b);
    }

    public List<Product> allProduct() {
        return products.findAll();
    }

    public Product getProduct(Long id) {
        return products.findById(id).orElseThrow(() -> missing("sản phẩm", id));
    }

    public ProductResponse saveProduct(Long id, ProductRequest input) {
        Product product = id == null
                ? new Product()
                : getProduct(id);

        Category category = categories.getById(input.categoryId());
        Brand brand = getBrand(input.brandId());

        product.setName(input.name().trim());
        product.setSku(input.sku().trim());
        product.setPrice(input.price());
        product.setQuantity(input.quantity());
        product.setActive(input.active());
        product.setDescription(input.description());
        product.setSpecifications(input.specifications());
        product.setCategory(category);
        product.setBrand(brand);

        Product savedProduct = products.save(product);
        return toProductResponse(savedProduct);
    }

    public void deleteProduct(Long id) {
        Product p = getProduct(id);
        if (images.existsByProductId(id))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Hãy xóa các hình ảnh của sản phẩm trước");
        products.delete(p);
    }

    private ProductImageResponse toProductImageResponse(ProductImage image) {
        return new ProductImageResponse(
                image.getId(),
                image.getProduct().getId(),
                image.getProduct().getName(),
                image.getImageUrl(),
                image.getAltText(),
                image.getSortOrder());
    }

    public List<ProductImageResponse> allProductImage() {
        return images.findAll()
                .stream()
                .map(this::toProductImageResponse)
                .toList();
    }

    public ProductImage getProductImage(Long id) {
        return images.findById(id)
                .orElseThrow(() -> missing("hình ảnh", id));
    }

    public ProductImageResponse getProductImageDetail(Long id) {
        return toProductImageResponse(getProductImage(id));
    }

    public ProductImageResponse saveProductImage(
            Long id,
            ProductImageRequest input) {

        Product product = getProduct(input.productId());

        ProductImage image = id == null
                ? new ProductImage()
                : getProductImage(id);

        image.setProduct(product);
        image.setImageUrl(input.imageUrl().trim());
        image.setAltText(input.altText());
        image.setSortOrder(input.sortOrder());

        return toProductImageResponse(images.save(image));
    }

    public void deleteProductImage(Long id) {
        images.delete(getProductImage(id));
    }

    private ProductResponse toProductResponse(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getName(),
                product.getPrice(),
                product.getQuantity(),
                product.getActive(),
                product.getSku(),
                product.getCategory().getId(),
                product.getBrand().getId(),
                product.getDescription(),
                product.getSpecifications());
    }

    public List<ProductResponse> getProducts() {
        return products.findAll()
                .stream()
                .map(this::toProductResponse)
                .toList();
    }

    public ProductResponse getProductDetail(Long id) {
        Product product = getProduct(id);
        return toProductResponse(product);
    }
}
