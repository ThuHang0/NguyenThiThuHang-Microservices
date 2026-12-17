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
import com.example.order_service.client.CustomerClient;
import com.example.order_service.client.InventoryClient;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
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
    private final InventoryClient inventoryClient;
    private final CustomerClient customerClient;
    private final ApplicationEventPublisher events;

    public OrderService(
            OrderRepository repository,
            ProductClient productClient,
            InventoryClient inventoryClient,
            CustomerClient customerClient,
            ApplicationEventPublisher events) {

        this.repository = repository;
        this.productClient = productClient;
        this.inventoryClient = inventoryClient;
        this.customerClient = customerClient;
        this.events = events;
    }

    @Transactional
    public OrderResponse createOrder(OrderRequest request) {
        Order order = new Order();
        order.initializeCod();

        var delivery = customerClient.delivery(request.customerId(), request.addressId());
        order.setCustomerId(delivery.customerId());
        order.setAddressId(delivery.addressId());
        // Snapshot người nhận từ Customer: không tin thông tin giao hàng do trình duyệt tự gửi.
        order.setCustomerName(delivery.recipientName());
        order.setPhone(delivery.phone());
        order.setAddress(delivery.address());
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
                    || !requestedItem.productId().equals(product.id())
                    || product.name() == null
                    || product.name().isBlank()
                    || product.price() == null
                    || product.price().signum() <= 0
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
        var stockMessage = new StockDeductionMessage(savedOrder.getId(), stockItems);
        // Đăng ký cả trước HTTP: nếu timeout nhưng Inventory đã giữ, rollback vẫn giải phóng theo mã đơn.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    try { inventoryClient.release(stockMessage); }
                    catch (RuntimeException ex) {
                        org.slf4j.LoggerFactory.getLogger(OrderService.class).error(
                                "Cần đối soát giữ hàng đơn #{} sau rollback (Inventory chưa sẵn sàng)", savedOrder.getId());
                    }
                }
            }
        });
        inventoryClient.reserve(stockMessage);
        savedOrder.updateInventory("RESERVED", null);
        events.publishEvent(stockMessage);

        return new OrderResponse(
                savedOrder.getId(),
                savedOrder.getTotalAmount(),
                savedOrder.getInventoryStatus(), savedOrder.getInventoryError(), savedOrder.getInventoryUpdatedAt(),
                savedOrder.getPaymentMethod(), savedOrder.getPaymentStatus(), savedOrder.getPaidAmount(), savedOrder.getPaidAt(), savedOrder.getCompletedAt(),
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
                order.getCustomerId(),
                order.getAddressId(),
                order.getCustomerName(),
                order.getPhone(),
                order.getAddress(),
                order.getNote(),
                order.getInventoryStatus(), order.getInventoryError(), order.getInventoryUpdatedAt(),
                order.getPaymentMethod(), order.getPaymentStatus(), order.getPaidAmount(), order.getPaidAt(), order.getCompletedAt(),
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
                    order.getInventoryStatus(), order.getInventoryError(), order.getInventoryUpdatedAt(),
                    order.getPaymentMethod(), order.getPaymentStatus(), order.getPaidAmount(), order.getPaidAt(), order.getCompletedAt(),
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

        if ("CANCELLED".equals(status)) {
            if ("PAID".equals(order.getPaymentStatus()))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Đơn đã thu tiền; không hủy qua luồng COD chưa thanh toán");
            inventoryClient.checkCancellation(order.getId());
            order.cancelCod();
        }
        if ("COMPLETED".equals(status) && (!"COD".equals(order.getPaymentMethod())
                || !"PAID".equals(order.getPaymentStatus()) || order.getPaidAt() == null
                || order.getPaidAmount() == null || order.getPaidAmount().compareTo(order.getTotalAmount()) != 0))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Phải xác nhận thu đủ tiền COD trước khi hoàn thành đơn");
        if (("SHIPPING".equals(status) || "COMPLETED".equals(status)) && !"DEDUCTED".equals(order.getInventoryStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Chưa trừ kho thành công, chưa thể giao hàng");
        if ("CANCELLED".equals(status)) order.updateInventory("RELEASE_PENDING", null);
        if ("COMPLETED".equals(status)) order.complete();
        else order.setStatus(status);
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
                saved.getInventoryStatus(), saved.getInventoryError(), saved.getInventoryUpdatedAt(),
                saved.getPaymentMethod(), saved.getPaymentStatus(), saved.getPaidAmount(), saved.getPaidAt(), saved.getCompletedAt(),
                saved.getStatus());
    }

    public OrderDetailResponse collectCod(Long id, com.example.order_service.dto.CodPaymentRequest request) {
        Order order = repository.findByIdForStatusUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đơn hàng"));
        if (!"COD".equals(order.getPaymentMethod()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Đơn cũ chưa đối soát hoặc không dùng COD");
        if (request.amount().compareTo(order.getTotalAmount()) != 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Số tiền thu phải bằng tổng tiền đã lưu của đơn hàng");
        if ("PAID".equals(order.getPaymentStatus())) {
            if (!Set.of("SHIPPING", "COMPLETED").contains(order.getStatus()) || order.getPaidAt() == null
                    || order.getPaidAmount() == null || order.getPaidAmount().compareTo(request.amount()) != 0)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Thông tin thanh toán cần được đối soát");
            return toDetailResponse(order);
        }
        if (!"SHIPPING".equals(order.getStatus()) || !"UNPAID".equals(order.getPaymentStatus())
                || !"DEDUCTED".equals(order.getInventoryStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Chỉ thu COD khi đơn đang giao và đã trừ kho thành công");
        order.collectCod();
        return toDetailResponse(order);
    }

    public OrderDetailResponse retryInventory(Long id) {
        Order order = repository.findByIdForStatusUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đơn hàng"));
        if ("CANCELLED".equals(order.getStatus())) {
            if ("RELEASED".equals(order.getInventoryStatus())) return toDetailResponse(order);
            inventoryClient.checkCancellation(id);
            order.updateInventory("RELEASE_PENDING", null);
            events.publishEvent(new StockRestorationMessage(id, order.getItems().stream()
                    .map(item -> new StockRestorationMessage.Item(item.getProductId(), item.getQuantity())).toList()));
        } else {
            if (!Set.of("PENDING", "CONFIRMED").contains(order.getStatus()))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Đơn hàng không còn chờ xử lý kho");
            if ("DEDUCTED".equals(order.getInventoryStatus())) return toDetailResponse(order);
            if ("RELEASED".equals(order.getInventoryStatus()))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Kho đã giải phóng đơn này; hãy hủy đơn");
            var message = new StockDeductionMessage(id, order.getItems().stream()
                    .map(item -> new StockDeductionMessage.Item(item.getProductId(), item.getQuantity())).toList());
            inventoryClient.reserve(message);
            order.updateInventory("RESERVED", null);
            events.publishEvent(message);
        }
        return toDetailResponse(order);
    }

    public void delete(Long id) {
        getById(id);
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Giữ lịch sử đơn hàng; dùng chức năng hủy để hoàn kho");
    }
}
