package com.example.product_service.service;

import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;

import jakarta.validation.Validator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.product_service.dto.StockDeductionMessage;
import com.example.product_service.entity.ProcessedStockOrder;
import com.example.product_service.entity.Product;
import com.example.product_service.repository.ProcessedStockOrderRepository;
import com.example.product_service.repository.ProductRepository;

@Service
public class StockService {

    private final ProductRepository products;
    private final ProcessedStockOrderRepository processedOrders;
    private final Validator validator;

    public StockService(ProductRepository products,
            ProcessedStockOrderRepository processedOrders, Validator validator) {
        this.products = products;
        this.processedOrders = processedOrders;
        this.validator = validator;
    }

    @Transactional
    public boolean deduct(StockDeductionMessage message) {
        if (message == null) {
            throw new IllegalArgumentException("Message không được null");
        }

        var violations = validator.validate(message);
        if (!violations.isEmpty()) {
            var violation = violations.iterator().next();
            throw new IllegalArgumentException(
                    violation.getPropertyPath() + ": " + violation.getMessage());
        }

        if (processedOrders.existsById(message.orderId())) {
            return false;
        }

        Set<Long> productIds = new HashSet<>();
        for (var item : message.items()) {
            if (!productIds.add(item.productId())) {
                throw new IllegalArgumentException("Sản phẩm bị lặp: " + item.productId());
            }
        }

        // Cùng transaction với cập nhật tồn kho; rollback sẽ xóa cả dấu xử lý.
        // Khóa chính order_id chặn hai Consumer cùng xử lý một đơn.
        processedOrders.saveAndFlush(new ProcessedStockOrder(message.orderId()));

        var sortedItems = message.items().stream()
                .sorted(Comparator.comparing(StockDeductionMessage.Item::productId))
                .toList();

        for (var item : sortedItems) {
            Product product = products.findByIdForStockUpdate(item.productId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Không tìm thấy sản phẩm " + item.productId()));

            if (!Boolean.TRUE.equals(product.getActive())) {
                throw new IllegalArgumentException("Sản phẩm đã ngừng bán: " + product.getName());
            }
            if (product.getQuantity() < item.quantity()) {
                throw new IllegalArgumentException("Không đủ tồn kho: " + product.getName());
            }

            product.setQuantity(product.getQuantity() - item.quantity());
        }

        return true;
    }
}
