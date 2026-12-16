package com.example.inventory_service.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;

@Component
public class ProductClient {
    private final RestClient client;
    public record ProductInfo(Long id, String name, Boolean active) {}

    public ProductClient(RestClient.Builder builder, @Value("${services.product.url}") String url) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000); factory.setReadTimeout(5000);
        client = builder.baseUrl(url).requestFactory(factory).build();
    }
    public ProductInfo requireProduct(Long id) {
        try {
            var p = client.get().uri("/api/products/{id}", id).retrieve().body(ProductInfo.class);
            if (p == null || !id.equals(p.id()) || p.name() == null || p.name().isBlank() || p.active() == null)
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Product Service trả dữ liệu không hợp lệ");
            return p;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404)
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy sản phẩm " + id);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Product Service tạm thời không sẵn sàng");
        } catch (ResourceAccessException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Không kết nối được Product Service, vui lòng thử lại");
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Không đọc được dữ liệu từ Product Service");
        }
    }
}
