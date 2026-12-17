package com.example.order_service.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;

@Component
public class CustomerClient {
    private final RestClient client;
    public record CustomerInfo(Long id, String fullName, String phone, Boolean active) {}
    public record AddressInfo(Long id, Long customerId, String recipientName, String phone,
                              String addressLine, String ward, String province) {}
    public record DeliverySnapshot(Long customerId, Long addressId, String recipientName, String phone, String address) {}

    public CustomerClient(RestClient.Builder builder,
            @Value("${services.customer.url:http://localhost:8083}") String url) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000); factory.setReadTimeout(5000);
        client = builder.baseUrl(url).requestFactory(factory).build();
    }
    public DeliverySnapshot delivery(Long customerId, Long addressId) {
        try {
            var customer = client.get().uri("/api/customers/{id}", customerId).retrieve().body(CustomerInfo.class);
            if (customer == null || !customerId.equals(customer.id()) || customer.active() == null
                    || !text(customer.fullName(), 150) || !phone(customer.phone())) throw malformed();
            if (!customer.active()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Khách hàng đã ngừng hoạt động, không thể đặt hàng");
            var address = client.get().uri("/api/customers/{id}/addresses/{addressId}", customerId, addressId)
                    .retrieve().body(AddressInfo.class);
            if (address == null || !addressId.equals(address.id()) || !customerId.equals(address.customerId())
                    || !text(address.recipientName(), 150) || !phone(address.phone())
                    || !text(address.addressLine(), 255) || !text(address.ward(), 100) || !text(address.province(), 100)) throw malformed();
            return new DeliverySnapshot(customerId, addressId, address.recipientName().strip(), address.phone(),
                    String.join(", ", address.addressLine().strip(), address.ward().strip(), address.province().strip()));
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy khách hàng hoặc địa chỉ thuộc khách đã chọn");
        } catch (ResourceAccessException ex) {
            throw unavailable();
        } catch (RestClientResponseException ex) {
            throw unavailable();
        } catch (RestClientException ex) {
            throw malformed();
        }
    }
    private boolean text(String s, int max) { return s != null && !s.isBlank() && s.length() <= max; }
    private boolean phone(String s) { return s != null && s.matches("0[0-9]{9}"); }
    private ResponseStatusException malformed() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Dữ liệu khách hàng hoặc địa chỉ trả về không hợp lệ");
    }
    private ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Chưa kiểm tra được thông tin khách hàng. Vui lòng thử lại sau");
    }
}
