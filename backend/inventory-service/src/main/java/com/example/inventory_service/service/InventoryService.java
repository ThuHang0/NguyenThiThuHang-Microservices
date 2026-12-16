package com.example.inventory_service.service;

import java.util.List;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.example.inventory_service.client.ProductClient;
import com.example.inventory_service.dto.*;
import com.example.inventory_service.entity.StockItem;
import com.example.inventory_service.repository.StockItemRepository;

@Service
@Transactional(readOnly = true)
public class InventoryService {
    private final StockItemRepository stocks;
    private final ProductClient products;
    public InventoryService(StockItemRepository stocks, ProductClient products) { this.stocks = stocks; this.products = products; }

    public StockPageResponse list(List<Long> productIds, Boolean active, Boolean lowStock, int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (productIds != null &&
                (productIds.isEmpty() || productIds.size() > 100 || productIds.stream().anyMatch(id -> id == null || id <= 0))))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Trang >= 0, kích thước 1–100, tối đa 100 mã sản phẩm dương");
        Specification<StockItem> spec = (root, query, cb) -> {
            var p = cb.conjunction();
            if (productIds != null) p = cb.and(p, root.get("productId").in(productIds));
            if (active != null) p = cb.and(p, cb.equal(root.get("active"), active));
            if (lowStock != null) {
                var low = cb.le(cb.diff(root.<Integer>get("onHand"), root.<Integer>get("reserved")), 5);
                p = cb.and(p, lowStock ? low : cb.not(low));
            }
            return p;
        };
        var result = stocks.findAll(spec, PageRequest.of(page, size, Sort.by("productId")));
        return new StockPageResponse(result.getContent().stream().map(StockResponse::from).toList(), page, size,
                result.getTotalElements(), result.getTotalPages());
    }
    public StockResponse get(Long productId) { positive(productId); return StockResponse.from(find(productId)); }

    @Transactional
    public StockResponse create(StockCreateRequest body) {
        if (stocks.existsById(body.productId()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Sản phẩm đã có dòng kho");
        products.requireProduct(body.productId());
        // persist thay vì merge: yêu cầu POST trùng không được ghi đè số lượng hiện có.
        var row = new StockItem(body.productId(), body.onHand(), body.active());
        stocks.saveAndFlush(row);
        return StockResponse.from(row);
    }
    @Transactional
    public StockResponse update(Long productId, StockUpdateRequest body) {
        positive(productId); var row = locked(productId);
        if (body.onHand() < row.getReserved())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tồn thực tế không được nhỏ hơn lượng đang giữ");
        row.setOnHand(body.onHand()); row.setActive(body.active());
        return StockResponse.from(row);
    }
    @Transactional
    public void deactivate(Long productId) { positive(productId); locked(productId).setActive(false); }

    private StockItem find(Long id) { return stocks.findById(id).orElseThrow(() -> missing(id)); }
    private StockItem locked(Long id) { return stocks.findForUpdate(id).orElseThrow(() -> missing(id)); }
    private ResponseStatusException missing(Long id) { return new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy dòng kho sản phẩm " + id); }
    private void positive(Long id) {
        if (id == null || id <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã sản phẩm phải là số dương");
    }
}
