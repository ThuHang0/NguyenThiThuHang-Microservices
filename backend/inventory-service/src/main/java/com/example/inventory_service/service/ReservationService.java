package com.example.inventory_service.service;

import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;
import jakarta.validation.Validator;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import com.example.inventory_service.dto.*;
import com.example.inventory_service.entity.*;
import com.example.inventory_service.repository.*;

@Service
public class ReservationService {
    private final StockItemRepository stocks;
    private final StockReservationRepository orders;
    private final Validator validator;
    private final TransactionTemplate tx;
    public ReservationService(StockItemRepository stocks, StockReservationRepository orders,
            Validator validator, PlatformTransactionManager manager) {
        this.stocks = stocks; this.orders = orders; this.validator = validator;
        tx = new TransactionTemplate(manager); tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        // Khóa các dòng đã tồn tại; tránh gap lock của REPEATABLE_READ khi nhiều mã đơn mới cùng được tạo.
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public record ReserveResult(ReservationResponse body, boolean created) {}

    @Transactional(readOnly = true)
    public ReservationResponse get(Long orderId) {
        positive(orderId);
        return ReservationResponse.from(orders.findById(orderId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy giữ hàng cho đơn " + orderId)));
    }
    public ReserveResult reserve(ReservationRequest request) {
        validate(request); Map<Long, Integer> items = items(new StockOperationRequest(request.items()));
        return execute(() -> {
            var existing = orders.findForUpdate(request.orderId());
            if (existing.isPresent()) {
                var r = existing.get(); sameItems(r, items);
                if (r.getStatus() == ReservationStatus.RELEASED) throw conflict("Đơn đã giải phóng/hủy, không được giữ lại");
                return new ReserveResult(ReservationResponse.from(r), false);
            }
            var r = orders.saveAndFlush(new StockReservation(request.orderId(), ReservationStatus.RESERVED, items));
            // TreeMap khóa theo productId tăng dần; lỗi một dòng rollback toàn bộ đơn.
            for (var item : items.entrySet()) {
                var stock = locked(item.getKey());
                if (!stock.getActive()) throw conflict("Dòng kho đã ngừng hoạt động: " + item.getKey());
                if (stock.getAvailable() < item.getValue()) throw conflict("Không đủ tồn khả dụng cho sản phẩm " + item.getKey());
                stock.setReserved(stock.getReserved() + item.getValue());
            }
            return new ReserveResult(ReservationResponse.from(r), true);
        });
    }
    public ReservationResponse deduct(Long orderId, StockOperationRequest request) {
        positive(orderId); var items = items(request);
        return execute(() -> {
            var r = orders.findForUpdate(orderId).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Phải giữ hàng trước khi trừ kho"));
            sameItems(r, items);
            if (r.getStatus() != ReservationStatus.RESERVED) return ReservationResponse.from(r);
            for (var item : items.entrySet()) {
                var stock = locked(item.getKey());
                // Kho ngừng hoạt động vẫn hoàn tất lượng đã giữ hợp lệ trước đó.
                if (stock.getReserved() < item.getValue()) throw conflict("Lượng giữ không khớp dữ liệu kho");
                stock.setReserved(stock.getReserved() - item.getValue());
                stock.setOnHand(stock.getOnHand() - item.getValue());
            }
            r.setStatus(ReservationStatus.DEDUCTED); return ReservationResponse.from(r);
        });
    }
    public ReservationResponse release(Long orderId, StockOperationRequest request) {
        positive(orderId); var items = items(request);
        return execute(() -> {
            var existing = orders.findForUpdate(orderId);
            if (existing.isEmpty()) {
                // Dấu hủy ngăn giữ/trừ đến sau; không tự tăng kho khi chưa từng giữ/trừ.
                return ReservationResponse.from(orders.saveAndFlush(new StockReservation(orderId, ReservationStatus.RELEASED, items)));
            }
            var r = existing.get(); sameItems(r, items);
            if (r.getStatus() == ReservationStatus.RELEASED) return ReservationResponse.from(r);
            for (var item : items.entrySet()) {
                var stock = locked(item.getKey());
                if (r.getStatus() == ReservationStatus.RESERVED) {
                    if (stock.getReserved() < item.getValue()) throw conflict("Lượng giữ không khớp dữ liệu kho");
                    stock.setReserved(stock.getReserved() - item.getValue());
                } else {
                    long onHand = (long) stock.getOnHand() + item.getValue();
                    if (onHand > Integer.MAX_VALUE) throw conflict("Tồn kho vượt giới hạn số nguyên");
                    stock.setOnHand((int) onHand);
                }
            }
            r.setStatus(ReservationStatus.RELEASED); return ReservationResponse.from(r);
        });
    }
    // Message Lab04 chưa có bước giữ đồng bộ: trừ nguyên tử và lưu cùng snapshot.
    // Message mới đã RESERVED đi qua đúng cùng state machine và không trừ lần hai.
    public ReservationResponse deductMessage(StockDeductionMessage message) {
        validate(message);
        var request = new StockOperationRequest(message.items().stream()
                .map(i -> new StockLine(i.productId(), i.quantity())).toList());
        var quantities = items(request);
        return execute(() -> {
            var existing = orders.findForUpdate(message.orderId());
            StockReservation r;
            if (existing.isPresent()) {
                r = existing.get(); sameItems(r, quantities);
                if (r.getStatus() != ReservationStatus.RESERVED) return ReservationResponse.from(r);
                for (var item : quantities.entrySet()) {
                    var stock = locked(item.getKey());
                    if (stock.getReserved() < item.getValue()) throw conflict("Lượng giữ không khớp dữ liệu kho");
                    stock.setReserved(stock.getReserved() - item.getValue());
                    stock.setOnHand(stock.getOnHand() - item.getValue());
                }
                r.setStatus(ReservationStatus.DEDUCTED);
            } else {
                r = orders.saveAndFlush(new StockReservation(message.orderId(), ReservationStatus.DEDUCTED, quantities));
                for (var item : quantities.entrySet()) {
                    var stock = locked(item.getKey());
                    if (!stock.getActive() || stock.getAvailable() < item.getValue()) throw conflict("Không đủ tồn khả dụng cho message cũ");
                    stock.setOnHand(stock.getOnHand() - item.getValue());
                }
            }
            return ReservationResponse.from(r);
        });
    }
    public ReservationResponse restoreMessage(StockRestorationMessage message) {
        validate(message);
        return release(message.orderId(), new StockOperationRequest(message.items().stream()
                .map(i -> new StockLine(i.productId(), i.quantity())).toList()));
    }

    private Map<Long, Integer> items(StockOperationRequest request) {
        validate(request); Map<Long, Integer> result = new TreeMap<>();
        for (var item : request.items())
            if (result.putIfAbsent(item.productId(), item.quantity()) != null) throw conflict("Sản phẩm bị lặp trong đơn: " + item.productId());
        return result;
    }
    private void sameItems(StockReservation r, Map<Long, Integer> items) {
        if (!r.getItems().equals(items)) throw conflict("Chi tiết không khớp lần xử lý trước của mã đơn");
    }
    private StockItem locked(Long id) {
        return stocks.findForUpdate(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy dòng kho sản phẩm " + id));
    }
    private void positive(Long id) {
        if (id == null || id <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã đơn phải là số dương");
    }
    private void validate(Object request) {
        if (request == null || !validator.validate(request).isEmpty())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã đơn, sản phẩm và số lượng không hợp lệ (1–1000 mỗi dòng, tối đa 100 dòng)");
    }
    private ResponseStatusException conflict(String message) { return new ResponseStatusException(HttpStatus.CONFLICT, message); }
    private <T> T execute(Supplier<T> work) {
        for (int attempt = 0; ; attempt++) {
            try { return tx.execute(status -> work.get()); }
            catch (DataIntegrityViolationException | PessimisticLockingFailureException ex) {
                // Cạnh tranh tạo trạng thái theo mã đơn: transaction lỗi đã rollback, đọc lại ở transaction mới.
                if (attempt >= 2) throw ex;
            }
        }
    }
}
