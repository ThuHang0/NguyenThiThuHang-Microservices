package com.example.order_service.service;

import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.example.order_service.dto.StockResultMessage;
import com.example.order_service.repository.OrderRepository;
import jakarta.validation.Validator;

@Service
public class StockResultService {
    private final OrderRepository orders;
    private final Validator validator;
    public StockResultService(OrderRepository orders, Validator validator) {
        this.orders = orders; this.validator = validator;
    }

    @Transactional
    public void accept(StockResultMessage message) {
        if (message == null || !validator.validate(message).isEmpty())
            throw new IllegalArgumentException("Kết quả kho không hợp lệ");
        if ("DEDUCTED".equals(message.result()) && !"DEDUCT".equals(message.operation()))
            throw new IllegalArgumentException("Sai thao tác kho");
        var order = orders.findByIdForStatusUpdate(message.orderId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy đơn nhận kết quả kho"));
        Map<Long, Integer> expected = new TreeMap<>(), actual = new TreeMap<>();
        order.getItems().forEach(item -> expected.put(item.getProductId(), item.getQuantity()));
        for (var item : message.items()) {
            if (actual.put(item.productId(), item.quantity()) != null)
                throw new IllegalArgumentException("Sản phẩm bị lặp");
        }
        if (!expected.equals(actual)) throw new IllegalArgumentException("Kết quả kho không khớp đơn hàng");
        String current = order.getInventoryStatus();
        if ("RELEASED".equals(current)) return; // Hoàn kho là trạng thái cuối, không bị message cũ ghi đè.
        String next = null, error = null;
        if ("RELEASED".equals(message.result())) next = "RELEASED";
        else if ("DEDUCT".equals(message.operation())) {
            if ("CANCELLED".equals(order.getStatus()) || current.startsWith("RELEASE")) return;
            if ("DEDUCTED".equals(message.result())) next = "DEDUCTED";
            else if (!"DEDUCTED".equals(current)) {
                next = "DEDUCT_FAILED";
                error = "Không trừ được kho. Kiểm tra tồn kho rồi gửi lại yêu cầu.";
            }
        } else if ("CANCELLED".equals(order.getStatus())) {
            next = "RELEASE_FAILED";
            error = "Không hoàn được kho. Kiểm tra Inventory rồi gửi lại yêu cầu.";
        }
        if (next != null) order.updateInventory(next, error);
    }
}
