package com.example.product_service.service;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import jakarta.validation.Validator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.example.product_service.dto.StockDeductionMessage;
import com.example.product_service.dto.StockRestorationMessage;
import com.example.product_service.entity.ProcessedStockOrder;
import com.example.product_service.entity.Product;
import com.example.product_service.repository.ProcessedStockOrderRepository;
import com.example.product_service.repository.ProductRepository;

@Service
public class StockService {

    private static final Logger log = LoggerFactory.getLogger(StockService.class);

    private final ProductRepository products;
    private final ProcessedStockOrderRepository processedOrders;
    private final Validator validator;
    private final TransactionTemplate transactions;

    public StockService(ProductRepository products,
            ProcessedStockOrderRepository processedOrders, Validator validator,
            PlatformTransactionManager transactionManager) {
        this.products = products;
        this.processedOrders = processedOrders;
        this.validator = validator;
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public boolean deduct(StockDeductionMessage message) {
        validate(message);
        Map<Long, Integer> quantities = new HashMap<>();
        message.items().forEach(item -> putItem(quantities, item.productId(), item.quantity()));

        return inTransaction(() -> {
            var order = findOrCreate(message.orderId());
            if (order.isCancelled() || order.isDeducted()) return false;

            for (Long productId : quantities.keySet().stream().sorted().toList()) {
                Product product = lockedProduct(productId);
                if (!Boolean.TRUE.equals(product.getActive())) {
                    throw new IllegalArgumentException("Sản phẩm đã ngừng bán: " + product.getName());
                }
                int quantity = quantities.get(productId);
                if (product.getQuantity() < quantity) {
                    throw new IllegalArgumentException("Không đủ tồn kho: " + product.getName());
                }
                product.setQuantity(product.getQuantity() - quantity);
            }
            order.markDeducted(quantities);
            return true;
        });
    }

    public boolean restore(StockRestorationMessage message) {
        validate(message);
        Map<Long, Integer> quantities = new HashMap<>();
        message.items().forEach(item -> putItem(quantities, item.productId(), item.quantity()));

        return inTransaction(() -> {
            var order = findOrCreate(message.orderId());
            if (order.isCancelled()) return false;

            if (order.isDeducted()) {
                if (!order.getItems().isEmpty() && !order.getItems().equals(quantities)) {
                    throw new IllegalArgumentException("Chi tiết hoàn kho không khớp đơn đã trừ kho");
                }
                // Tương thích đơn đã trừ trước khi có bảng lưu chi tiết tồn kho.
                // Chi tiết của các đơn cũ này lấy từ message do Order Service phát.
                if (order.getItems().isEmpty()) {
                    log.warn("Hoàn kho đơn cũ #{} theo chi tiết từ Order Service", message.orderId());
                }
                Map<Long, Integer> restoredItems = order.getItems().isEmpty()
                        ? quantities : order.getItems();
                for (Long productId : restoredItems.keySet().stream().sorted().toList()) {
                    Product product = lockedProduct(productId);
                    long updated = (long) product.getQuantity() + restoredItems.get(productId);
                    if (updated > Integer.MAX_VALUE) {
                        throw new IllegalArgumentException("Số lượng tồn kho vượt giới hạn: " + product.getName());
                    }
                    // Sản phẩm ngừng bán vẫn được nhận lại hàng đã trừ.
                    product.setQuantity((int) updated);
                }
            }
            // Nếu hủy đến trước, đánh dấu để message trừ đến sau bị bỏ qua.
            order.markCancelled();
            return true;
        });
    }

    private ProcessedStockOrder findOrCreate(Long orderId) {
        return processedOrders.findByIdForUpdate(orderId)
                .orElseGet(() -> processedOrders.saveAndFlush(new ProcessedStockOrder(orderId)));
    }

    private Product lockedProduct(Long id) {
        return products.findByIdForStockUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy sản phẩm " + id));
    }

    private void validate(Object message) {
        if (message == null) throw new IllegalArgumentException("Message không được null");
        var violations = validator.validate(message);
        if (!violations.isEmpty()) {
            var violation = violations.iterator().next();
            throw new IllegalArgumentException(violation.getPropertyPath() + ": " + violation.getMessage());
        }
    }

    private void putItem(Map<Long, Integer> quantities, Long id, Integer quantity) {
        if (quantities.putIfAbsent(id, quantity) != null) {
            throw new IllegalArgumentException("Sản phẩm bị lặp: " + id);
        }
    }

    private boolean inTransaction(Supplier<Boolean> work) {
        for (int attempt = 0; ; attempt++) {
            try {
                return Boolean.TRUE.equals(transactions.execute(status -> work.get()));
            } catch (DataIntegrityViolationException | PessimisticLockingFailureException ex) {
                // Hai message có thể cùng tạo hàng trạng thái lần đầu.
                // Transaction lỗi đã rollback; đọc và khóa lại hàng ở transaction mới.
                if (attempt >= 1) throw ex;
            }
        }
    }
}
