package com.example.product_service.service;

import java.util.List;
import com.example.product_service.entity.*;
import com.example.product_service.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class CatalogService {
    private final BrandRepository brands;
    private final ProductRepository products;
    private final ProductImageRepository images;
    private final CategoryService categories;

    public CatalogService(BrandRepository brands, ProductRepository products,
                          ProductImageRepository images, CategoryService categories) {
        this.brands=brands; this.products=products; this.images=images; this.categories=categories;
    }
    private ResponseStatusException missing(String label, Long id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy " + label + " " + id);
    }
    public List<Brand> allBrand() { return brands.findAll(); }
    public Brand getBrand(Long id) { return brands.findById(id).orElseThrow(() -> missing("thương hiệu",id)); }
    public Brand saveBrand(Long id, Brand input) {
        Brand b=id==null ? new Brand() : getBrand(id);
        b.setName(input.getName().trim()); b.setDescription(input.getDescription());
        return brands.save(b);
    }
    public void deleteBrand(Long id) {
        Brand b=getBrand(id);
        if(products.existsByBrandId(id)) throw new ResponseStatusException(HttpStatus.CONFLICT,"Thương hiệu đang có sản phẩm");
        brands.delete(b);
    }
    public List<Product> allProduct() { return products.findAll(); }
    public Product getProduct(Long id) { return products.findById(id).orElseThrow(() -> missing("sản phẩm",id)); }
    public Product saveProduct(Long id, Product input) {
        if(input.getCategory().getId()==null || input.getBrand().getId()==null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Cần category.id và brand.id");
        Category category=categories.getById(input.getCategory().getId());
        Brand brand=getBrand(input.getBrand().getId());
        Product p=id==null ? new Product() : getProduct(id);
        p.setName(input.getName().trim()); p.setSku(input.getSku().trim());
        p.setPrice(input.getPrice()); p.setQuantity(input.getQuantity());
        p.setDescription(input.getDescription()); p.setSpecifications(input.getSpecifications());
        p.setActive(input.getActive()); p.setCategory(category); p.setBrand(brand);
        return products.save(p);
    }
    public void deleteProduct(Long id) {
        Product p=getProduct(id);
        if(images.existsByProductId(id)) throw new ResponseStatusException(HttpStatus.CONFLICT,"Hãy xóa các hình ảnh của sản phẩm trước");
        products.delete(p);
    }
    public List<ProductImage> allProductImage() { return images.findAll(); }
    public ProductImage getProductImage(Long id) { return images.findById(id).orElseThrow(() -> missing("hình ảnh",id)); }
    public ProductImage saveProductImage(Long id, ProductImage input) {
        if(input.getProduct().getId()==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Cần product.id");
        Product p=getProduct(input.getProduct().getId());
        ProductImage image=id==null ? new ProductImage() : getProductImage(id);
        image.setProduct(p); image.setImageUrl(input.getImageUrl());
        image.setAltText(input.getAltText()); image.setSortOrder(input.getSortOrder());
        return images.save(image);
    }
    public void deleteProductImage(Long id) { images.delete(getProductImage(id)); }
}
