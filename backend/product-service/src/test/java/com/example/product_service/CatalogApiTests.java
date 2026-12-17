package com.example.product_service;

import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CatalogApiTests {
    @LocalServerPort
    int port;
    final HttpClient client = HttpClient.newHttpClient();
    final JsonMapper json = new JsonMapper();

    HttpResponse<String> call(String method, String path, String body) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api" + path))
                .header("Content-Type", "application/json")
                .method(method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .build(), HttpResponse.BodyHandlers.ofString());
    }

    long id(HttpResponse<String> response) {
        assertEquals(201, response.statusCode(), response.body());
        return json.readTree(response.body()).get("id").asLong();
    }

    @Test
    void catalogCrudAndConstraints() throws Exception {
        long c = id(call("POST", "/categories", "{\"name\":\"Điện thoại test\"}"));
        long b = id(call("POST", "/brands", "{\"name\":\"Apple test\"}"));
        String product = """
                {
                  "name": "iPhone test",
                  "sku": "TEST-001",
                  "price": 19990000,
                  "quantity": 0,
                  "active": true,
                  "categoryId": %d,
                  "brandId": %d
                }
                """.formatted(c, b);
        long p = id(call("POST", "/products", product));
        assertEquals(200, call("GET", "/products/" + p, null).statusCode());
        assertEquals(200, call("GET", "/products", null).statusCode());
        assertEquals(409, call("POST", "/products", product).statusCode());
        assertEquals(409, call("DELETE", "/brands/" + b, null).statusCode());
        assertEquals(409, call("DELETE", "/categories/" + c, null).statusCode());
        assertEquals(400, call("POST", "/products", product.replace("19990000", "-1")).statusCode());
        assertEquals(
                404,
                call(
                        "POST",
                        "/products",
                        product.replace(
                                "\"categoryId\": " + c,
                                "\"categoryId\": 999999"))
                        .statusCode());
        String image = """
        {
          "productId": %d,
          "imageUrl": "/phone-blue.svg",
          "altText": "Ảnh kiểm tra API",
          "sortOrder": 0
        }
        """.formatted(p);
        long i = id(call("POST", "/product-images", image));
        assertEquals(200, call("PUT", "/product-images/" + i, image.replace("blue", "purple")).statusCode());
        assertEquals(200, call("GET", "/product-images/" + i, null).statusCode());
        assertEquals(409, call("DELETE", "/products/" + p, null).statusCode());
        assertEquals(200, call("PUT", "/products/" + p, product.replace("19990000", "18990000")).statusCode());
        assertEquals(200, call("PUT", "/categories/" + c, "{\"name\":\"Smartphone test\"}").statusCode());
        assertEquals(200, call("PUT", "/brands/" + b, "{\"name\":\"Brand updated\"}").statusCode());
        assertEquals(204, call("DELETE", "/product-images/" + i, null).statusCode());
        assertEquals(204, call("DELETE", "/products/" + p, null).statusCode());
        assertEquals(204, call("DELETE", "/brands/" + b, null).statusCode());
        assertEquals(204, call("DELETE", "/categories/" + c, null).statusCode());
        assertEquals(404, call("GET", "/products/" + p, null).statusCode());
        assertEquals(400, call("POST", "/categories", "{\"name\":\" \"}").statusCode());
    }
}
