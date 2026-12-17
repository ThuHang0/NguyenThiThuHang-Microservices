package com.example.order_service;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import com.sun.net.httpserver.HttpServer;
import com.example.order_service.config.StockRabbitMQConfig;
import com.example.order_service.dto.StockDeductionMessage;

import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT
)
class OrderApiTests {

    private static final HttpServer PRODUCT_STUB = startProductStub();

    @LocalServerPort
    private int port;
    @org.springframework.beans.factory.annotation.Autowired com.example.order_service.service.StockResultService stockResults;
    @org.springframework.beans.factory.annotation.Autowired com.example.order_service.service.OrderService orders;

    @MockitoBean
    private RabbitTemplate rabbitTemplate;
    @MockitoBean private com.example.order_service.client.InventoryClient inventoryClient;
    @MockitoBean private com.example.order_service.client.CustomerClient customerClient;
    @org.junit.jupiter.api.BeforeEach
    void inventoryRules() {
        org.mockito.Mockito.when(customerClient.delivery(1L, 10L)).thenReturn(
            new com.example.order_service.client.CustomerClient.DeliverySnapshot(1L, 10L, "Khách kiểm thử", "0901234567", "123 Nguyễn Trãi"));
        org.mockito.Mockito.doAnswer(call -> {
            StockDeductionMessage m=call.getArgument(0);
            if(m.items().stream().anyMatch(i -> i.quantity()>10))
                throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"Thiếu hàng");
            return null;
        }).when(inventoryClient).reserve(org.mockito.ArgumentMatchers.any());
    }

    private final HttpClient client = HttpClient.newHttpClient();
    private final JsonMapper json = new JsonMapper();

    private static HttpServer startProductStub() {
        try {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress("127.0.0.1", 0),
                    0
            );

            server.createContext("/api/products/", exchange -> {
                String path = exchange.getRequestURI().getPath();

                int status;
                String body;

                switch (path) {
                    case "/api/products/1" -> {
                        status = 200;
                        body = """
                                {
                                  "id": 1,
                                  "name": "Điện thoại A",
                                  "price": 100.10,
                                  "quantity": 10,
                                  "active": true
                                }
                                """;
                    }

                    case "/api/products/2" -> {
                        status = 200;
                        body = """
                                {
                                  "id": 2,
                                  "name": "Điện thoại B",
                                  "price": 20.25,
                                  "quantity": 10,
                                  "active": true
                                }
                                """;
                    }

                    case "/api/products/500" -> {
                        status = 500;
                        body = """
                                {"message":"Lỗi Product Service giả"}
                                """;
                    }

                    default -> {
                        status = 404;
                        body = """
                                {"message":"Không tìm thấy sản phẩm"}
                                """;
                    }
                }

                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);

                exchange.getResponseHeaders().set(
                        "Content-Type",
                        "application/json; charset=UTF-8"
                );

                exchange.sendResponseHeaders(status, bytes.length);

                try (var output = exchange.getResponseBody()) {
                    output.write(bytes);
                }
            });

            server.start();
            return server;

        } catch (IOException ex) {
            throw new IllegalStateException(
                    "Không khởi động được Product Service giả",
                    ex
            );
        }
    }

    @DynamicPropertySource
    static void configureProductUrl(DynamicPropertyRegistry registry) {
        registry.add(
                "services.product.url",
                () -> "http://127.0.0.1:"
                        + PRODUCT_STUB.getAddress().getPort()
        );
    }

    @AfterAll
    static void stopProductStub() {
        PRODUCT_STUB.stop(0);
    }

    private HttpResponse<String> call(
            String method,
            String path,
            String body) throws Exception {

        HttpRequest request = HttpRequest.newBuilder(
                        URI.create(
                                "http://localhost:"
                                        + port
                                        + "/api/orders"
                                        + path
                        )
                )
                .header("Content-Type", "application/json")
                .method(
                        method,
                        body == null
                                ? HttpRequest.BodyPublishers.noBody()
                                : HttpRequest.BodyPublishers.ofString(body)
                )
                .build();

        return client.send(
                request,
                HttpResponse.BodyHandlers.ofString()
        );
    }

    @Test
    void createOrderAndManageStatus() throws Exception {
        String input = """
                {
                  "customerId": 1,
                  "addressId": 10,
                  "items": [
                    {"productId": 1, "quantity": 3},
                    {"productId": 2, "quantity": 2}
                  ]
                }
                """;

        // 100.10 × 3 + 20.25 × 2 = 340.80
        var created = call("POST", "", input);

        assertEquals(201, created.statusCode(), created.body());

        var createdBody = json.readTree(created.body());
        long id = createdBody.get("id").asLong();

        assertEquals(
                0,
                new BigDecimal("340.80").compareTo(
                        createdBody.get("totalAmount").decimalValue()
                )
        );

        assertEquals(
                "PENDING",
                createdBody.get("status").asText()
        );

        // Kiểm tra DTO chi tiết và giá lấy từ Product Service.
        var detail = call("GET", "/" + id, null);

        assertEquals(200, detail.statusCode(), detail.body());

        var detailBody = json.readTree(detail.body());

        assertEquals(
                "Khách kiểm thử",
                detailBody.get("customerName").asText()
        );

        assertEquals(2, detailBody.get("items").size());

        var firstItem = detailBody.get("items").get(0);

        assertEquals("Điện thoại A", firstItem.get("productName").asText());

        assertEquals(
                0,
                new BigDecimal("100.10").compareTo(
                        firstItem.get("unitPrice").decimalValue()
                )
        );

        assertEquals(
                0,
                new BigDecimal("300.30").compareTo(
                        firstItem.get("subtotal").decimalValue()
                )
        );

        assertEquals(200, call("GET", "", null).statusCode());

        // Chưa xác nhận thì không được chuyển thẳng sang hoàn thành.
        assertEquals(
                400,
                call(
                        "PATCH",
                        "/" + id + "/status",
                        "{\"status\":\"COMPLETED\"}"
                ).statusCode()
        );

        var confirmed = call(
                "PATCH",
                "/" + id + "/status",
                "{\"status\":\"CONFIRMED\"}"
        );

        assertEquals(200, confirmed.statusCode(), confirmed.body());

        assertEquals(
                "CONFIRMED",
                json.readTree(confirmed.body()).get("status").asText()
        );

        var stockSnapshot = orders.getDetail(id);
        stockResults.accept(new com.example.order_service.dto.StockResultMessage(id, "DEDUCT", "DEDUCTED", null,
                stockSnapshot.items().stream().map(item -> new com.example.order_service.dto.StockResultMessage.Item(item.productId(), item.quantity())).toList()));
        // PUT cũng phải tuân theo quy tắc chuyển trạng thái.
        assertEquals(
                400,
                call(
                        "PUT",
                        "/" + id,
                        "{\"status\":\"PENDING\"}"
                ).statusCode()
        );

        assertEquals(
                200,
                call(
                        "PATCH",
                        "/" + id + "/status",
                        "{\"status\":\"SHIPPING\"}"
                ).statusCode()
        );

        for (String invalid : new String[] { "{}", "{\"amount\":null}", "{\"amount\":0}", "{\"amount\":-1}", "{\"amount\":1.001}", "{\"amount\":10000000000000}" })
            assertEquals(400, call("POST", "/" + id + "/payment/cod", invalid).statusCode());
        assertEquals(404, call("POST", "/9999999999/payment/cod", "{\"amount\":1}").statusCode());
        assertEquals(409, call("POST", "/" + id + "/payment/cod", "{\"amount\":1}").statusCode());
        assertEquals(409, call("PATCH", "/" + id + "/status", "{\"status\":\"COMPLETED\"}").statusCode());
        assertEquals(200, call("POST", "/" + id + "/payment/cod", "{\"amount\":" + stockSnapshot.totalAmount() + "}").statusCode());
        assertEquals(
                200,
                call(
                        "PATCH",
                        "/" + id + "/status",
                        "{\"status\":\"COMPLETED\"}"
                ).statusCode()
        );

        assertEquals(
                400,
                call(
                        "PATCH",
                        "/" + id + "/status",
                        "{\"status\":\"CANCELLED\"}"
                ).statusCode()
        );

        // Dữ liệu đầu vào không hợp lệ.
        assertEquals(
                400,
                call(
                        "POST",
                        "",
                        input.replace("\"quantity\": 3", "\"quantity\": 0")
                ).statusCode()
        );

        assertEquals(
                400,
                call(
                        "POST",
                        "",
                        input.replace("\"customerId\": 1", "\"customerId\": 0")
                ).statusCode()
        );

        // Số lượng lớn hơn tồn kho.
        assertEquals(
                409,
                call(
                        "POST",
                        "",
                        input.replace("\"quantity\": 3", "\"quantity\": 11")
                ).statusCode()
        );

        // Sản phẩm không tồn tại.
        assertEquals(
                404,
                call(
                        "POST",
                        "",
                        input.replace("\"productId\": 1", "\"productId\": 999")
                ).statusCode()
        );

        // Product Service trả lỗi bất ngờ.
        assertEquals(
                502,
                call(
                        "POST",
                        "",
                        input.replace("\"productId\": 1", "\"productId\": 500")
                ).statusCode()
        );

        // Các yêu cầu thất bại không được tạo thêm đơn.
        var allOrders = call("GET", "", null);
        assertEquals(200, allOrders.statusCode(), allOrders.body());
        assertEquals(1, json.readTree(allOrders.body()).size());

        // Chỉ đơn hợp lệ phát message, chứa đúng dữ liệu đã lưu.
        var stockMessage = ArgumentCaptor.forClass(StockDeductionMessage.class);
        verify(rabbitTemplate, times(1)).convertAndSend(
                eq(StockRabbitMQConfig.STOCK_EXCHANGE),
                eq(StockRabbitMQConfig.STOCK_ROUTING_KEY), stockMessage.capture());
        assertEquals(id, stockMessage.getValue().orderId());
        assertEquals(java.util.List.of(
                new StockDeductionMessage.Item(1L, 3),
                new StockDeductionMessage.Item(2L, 2)), stockMessage.getValue().items());

        assertEquals(
                409,
                call("DELETE", "/" + id, null).statusCode()
        );

        assertEquals(
                200,
                call("GET", "/" + id, null).statusCode()
        );
    }
}
