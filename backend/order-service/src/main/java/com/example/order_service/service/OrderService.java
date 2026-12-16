package com.example.order_service.service;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.example.order_service.client.ProductClient;
import com.example.order_service.dto.OrderDetailResponse;
import com.example.order_service.dto.OrderItemRequest;
import com.example.order_service.dto.OrderItemResponse;
import com.example.order_service.dto.OrderRequest;
import com.example.order_service.dto.OrderResponse;
import com.example.order_service.dto.ProductResponse;
import com.example.order_service.dto.StockDeductionMessage;
import com.example.order_service.dto.StockRestorationMessage;
import com.example.order_service.entity.Order;
import com.example.order_service.entity.OrderItem;
import com.example.order_service.repository.OrderRepository;

@Service
@Transactional
public class OrderService {
    private final OrderRepository repository;
    private final ProductClient productClient;
    private final ApplicationEventPublisher events;

    public OrderService(
            OrderRepository repository,
            ProductClient productClient,
            ApplicationEventPublisher events) {

        this.repository = repository;
        this.productClient = productClient;
        this.events = events;
    }

    @Transactional
    public OrderResponse createOrder(OrderRequest request) {
        Order order = new Order();

        order.setCustomerName(request.customerName().trim());
        order.setPhone(request.phone());
        order.setAddress(request.address().trim());
        order.setNote(request.note());
        order.setStatus("PENDING");

        BigDecimal totalAmount = BigDecimal.ZERO;
        Set<Long> productIds = new HashSet<>();

        for (OrderItemRequest requestedItem : request.items()) {
            // Mỗi sản phẩm chỉ xuất hiện một dòng trong đơn.
            if (!productIds.add(requestedItem.productId())) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Sản phẩm bị lặp trong đơn hàng: "
                                + requestedItem.productId());
            }

            // Lấy tên, giá và thông tin sản phẩm từ Product Service.
            ProductResponse product = productClient.getById(requestedItem.productId());

            if (product == null
                    || product.name() == null
                    || product.name().isBlank()
                    || product.price() == null
                    || product.price().signum() <= 0
                    || product.quantity() == null
                    || product.active() == null) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY,
                        "Product Service trả về dữ liệu không hợp lệ");
            }

            if (!product.active()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Sản phẩm đã ngừng kinh doanh: " + product.name());
            }

            if (requestedItem.quantity() > product.quantity()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Sản phẩm không đủ số lượng: " + product.name());
            }

            BigDecimal subtotal = product.price().multiply(
                    BigDecimal.valueOf(requestedItem.quantity()));

            totalAmount = totalAmount.add(subtotal);

            OrderItem item = new OrderItem();
            item.setProductId(requestedItem.productId());
            item.setProductName(product.name());
            item.setUnitPrice(product.price());
            item.setQuantity(requestedItem.quantity());

            order.getItems().add(item);
        }

        // Khớp giới hạn DECIMAL(15,2) của database.
        if (totalAmount.compareTo(
                new BigDecimal("9999999999999.99")) > 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Tổng tiền vượt giới hạn lưu trữ");
        }

        order.setTotalAmount(totalAmount);

        Order savedOrder = repository.save(order);

        // DTO độc lập với Entity; StockProducer chỉ gửi sau khi transaction commit.
        var stockItems = savedOrder.getItems().stream()
                .map(item -> new StockDeductionMessage.Item(
                        item.getProductId(), item.getQuantity()))
                .toList();
        events.publishEvent(new StockDeductionMessage(savedOrder.getId(), stockItems));

        return new OrderResponse(
                savedOrder.getId(),
                savedOrder.getTotalAmount(),
                savedOrder.getStatus());
    }

    private OrderItemResponse toItemResponse(OrderItem item) {
        return new OrderItemResponse(
                item.getId(),
                item.getProductId(),
                item.getProductName(),
                item.getUnitPrice(),
                item.getQuantity(),
                item.getSubtotal());
    }

    private OrderDetailResponse toDetailResponse(Order order) {
        List<OrderItemResponse> items = order.getItems()
                .stream()
                .map(this::toItemResponse)
                .toList();

        return new OrderDetailResponse(
                order.getId(),
                order.getCustomerName(),
                order.getPhone(),
                order.getAddress(),
                order.getNote(),
                order.getStatus(),
                order.getCreatedAt(),
                order.getTotalAmount(),
                items);
    }

    public List<OrderDetailResponse> getAll() {
        return repository.findAll()
                .stream()
                .map(this::toDetailResponse)
                .toList();
    }

    public OrderDetailResponse getDetail(Long id) {
        return toDetailResponse(getById(id));
    }

    public ProductResponse getProduct(Long productId) {
        return productClient.getById(productId);
    }

    public Order getById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đơn hàng " + id));
    }

    public Order save(Long id, Order input) {
        Order order = id == null ? new Order() : getById(id);
        BigDecimal total = input.getItems().stream()
                .map(i -> i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.precision() - total.scale() > 13)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tổng tiền vượt giới hạn lưu trữ");
        order.setCustomerName(input.getCustomerName().trim());
        order.setPhone(input.getPhone());
        order.setAddress(input.getAddress().trim());
        order.setNote(input.getNote());
        order.setStatus(input.getStatus());
        order.getItems().clear();
        for (OrderItem inputItem : input.getItems()) {
            OrderItem item = new OrderItem();
            item.setProductId(inputItem.getProductId());
            item.setProductName(inputItem.getProductName());
            item.setUnitPrice(inputItem.getUnitPrice());
            item.setQuantity(inputItem.getQuantity());
            order.getItems().add(item);
        }
        order.setTotalAmount(total);
        return repository.save(order);
    }

    public OrderResponse updateStatus(Long id, String status) {
        Order order = repository.findByIdForStatusUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Không tìm thấy đơn hàng " + id));
        String current = order.getStatus();

        // Gửi lại cùng trạng thái không làm thay đổi đơn.
        if (current.equals(status)) {
            return new OrderResponse(
                    order.getId(),
                    order.getTotalAmount(),
                    order.getStatus());
        }

        boolean allowed = switch (current) {
            case "PENDING" ->
                status.equals("CONFIRMED")
                        || status.equals("CANCELLED");

            case "CONFIRMED" ->
                status.equals("SHIPPING")
                        || status.equals("CANCELLED");

            case "SHIPPING" ->
                status.equals("COMPLETED");

            default -> false;
        };

        if (!allowed) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Không thể chuyển từ " + current + " sang " + status);
        }

        order.setStatus(status);
        Order saved = repository.save(order);

        if ("CANCELLED".equals(status)) {
            var items = saved.getItems().stream()
                    .map(item -> new StockRestorationMessage.Item(
                            item.getProductId(), item.getQuantity()))
                    .toList();
            events.publishEvent(new StockRestorationMessage(saved.getId(), items));
        }

        return new OrderResponse(
                saved.getId(),
                saved.getTotalAmount(),
                saved.getStatus());
    }

    public void delete(Long id) {
        repository.delete(getById(id));
    }
}
