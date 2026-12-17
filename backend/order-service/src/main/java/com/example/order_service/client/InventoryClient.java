package com.example.order_service.client;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;
import com.example.order_service.dto.StockDeductionMessage;

@Component
public class InventoryClient {
    private final RestClient client;
    public record InventoryState(Long orderId, String status) {}
    public InventoryClient(RestClient.Builder builder, @Value("${services.inventory.url}") String url) {
        var factory = new SimpleClientHttpRequestFactory(); factory.setConnectTimeout(3000); factory.setReadTimeout(5000);
        client = builder.baseUrl(url).requestFactory(factory).build();
    }
    public void reserve(StockDeductionMessage message) {
        try {
            var r = client.post().uri("/api/stock-reservations").body(message).retrieve().body(InventoryState.class);
            if (r == null || !message.orderId().equals(r.orderId()) || r.status() == null || !List.of("RESERVED", "DEDUCTED").contains(r.status()))
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Inventory trả trạng thái giữ hàng không hợp lệ");
        } catch (RestClientException ex) { throw remote(ex); }
    }
    public void checkCancellation(Long orderId) {
        try {
            var r = client.get().uri("/api/stock-reservations/{id}", orderId).retrieve().body(InventoryState.class);
            if (r == null || !orderId.equals(r.orderId()) || r.status() == null || !List.of("RESERVED", "DEDUCTED", "RELEASED").contains(r.status()))
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Inventory trả dữ liệu không hợp lệ");
        } catch (HttpClientErrorException.NotFound ex) {
            // Đơn Lab04 chưa có message/giữ hàng: Consumer sẽ ghi dấu hủy, không tự tăng kho.
        } catch (RestClientException ex) { throw remote(ex); }
    }
    public void release(StockDeductionMessage message) {
        try { client.post().uri("/api/stock-reservations/{id}/release", message.orderId())
                .body(Map.of("items", message.items())).retrieve().toBodilessEntity(); }
        catch (RestClientException ex) { throw remote(ex); }
    }
    private ResponseStatusException remote(RestClientException ex) {
        if (ex instanceof RestClientResponseException r && (r.getStatusCode().value() == 404 || r.getStatusCode().value() == 409))
            return new ResponseStatusException(r.getStatusCode(), r.getStatusCode().value() == 409
                    ? "Inventory từ chối: thiếu tồn khả dụng hoặc mã đơn/chi tiết không khớp" : "Chưa có dòng kho cho sản phẩm");
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Inventory Service tạm thời không sẵn sàng, vui lòng thử lại");
    }
}
