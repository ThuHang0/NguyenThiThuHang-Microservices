package com.example.customer_service;

import java.net.URI;
import java.net.http.*;
import java.util.List;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import com.example.customer_service.repository.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CustomerApiTests {
    @LocalServerPort int port;
    @Autowired CustomerRepository customers;
    @Autowired CustomerAddressRepository addresses;
    private final HttpClient client = HttpClient.newHttpClient();
    private final JsonMapper json = new JsonMapper();
    private static final String CUSTOMER = """
            {"fullName":" Nguyễn An ","phone":"0901234567","email":" AN@EXAMPLE.COM ","active":true}
            """;
    private static final String ADDRESS = """
            {"recipientName":" Nguyễn An ","phone":"0901234567","addressLine":" 123 Đường A ",
             "ward":"Bến Thành","province":"TP. Hồ Chí Minh"}
            """;

    @BeforeEach void clean() { addresses.deleteAllInBatch(); customers.deleteAllInBatch(); }

    private HttpResponse<String> call(String method, String path, String body) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/customers" + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .build(), HttpResponse.BodyHandlers.ofString());
    }
    private long created(String path, String body) throws Exception {
        var r = call("POST", path, body); assertEquals(201, r.statusCode(), r.body()); return tree(r).get("id").asLong();
    }
    private JsonNode tree(HttpResponse<String> response) { return json.readTree(response.body()); }

    @Test void customerCrudNormalizesDataAndRetainsInactiveReferences() throws Exception {
        long id = created("", CUSTOMER);
        var found = tree(call("GET", "/" + id, null));
        assertEquals("Nguyễn An", found.get("fullName").asText());
        assertEquals("an@example.com", found.get("email").asText());
        assertEquals(200, call("PUT", "/" + id, CUSTOMER.replace("Nguyễn An", "Nguyễn Bình")).statusCode());
        assertEquals(204, call("DELETE", "/" + id, null).statusCode());
        assertEquals(204, call("DELETE", "/" + id, null).statusCode());
        assertFalse(tree(call("GET", "/" + id, null)).get("active").asBoolean());
        assertEquals(1, customers.count());
        assertEquals(200, call("PUT", "/" + id, CUSTOMER).statusCode());
        assertTrue(tree(call("GET", "/" + id, null)).get("active").asBoolean());
        assertEquals(404, call("GET", "/999999", null).statusCode());
        assertEquals(404, call("PUT", "/999999", CUSTOMER).statusCode());
        assertEquals(404, call("DELETE", "/999999", null).statusCode());
    }

    @Test void duplicatePhoneAndNormalizedEmailConflictButOptionalEmailCanBeShared() throws Exception {
        long first = created("", CUSTOMER);
        assertEquals(409, call("POST", "", CUSTOMER.replace("AN@EXAMPLE.COM", "other@example.com")).statusCode());
        assertEquals(409, call("POST", "", CUSTOMER.replace("0901234567", "0901234568")).statusCode());
        long second = created("", CUSTOMER.replace("0901234567", "0901234568").replace(" AN@EXAMPLE.COM ", ""));
        created("", CUSTOMER.replace("0901234567", "0901234569").replace(" AN@EXAMPLE.COM ", ""));
        assertEquals(409, call("PUT", "/" + second, CUSTOMER).statusCode());
        assertEquals(200, call("PUT", "/" + first, CUSTOMER).statusCode());
        assertTrue(tree(call("GET", "/" + second, null)).get("email").isNull());
    }

    @Test void searchActiveFilterPaginationAndLiteralWildcards() throws Exception {
        long first = created("", CUSTOMER);
        created("", CUSTOMER.replace("Nguyễn An", "Test 100%").replace("0901234567", "0901234568").replace(" AN@EXAMPLE.COM ", ""));
        call("DELETE", "/" + first, null);
        var page = tree(call("GET", "?page=0&size=1", null));
        assertEquals(2, page.get("totalElements").asInt()); assertEquals(2, page.get("totalPages").asInt());
        assertEquals(1, page.get("content").size());
        assertEquals(1, tree(call("GET", "?active=false", null)).get("totalElements").asInt());
        assertEquals(1, tree(call("GET", "?q=AN%40EXAMPLE.COM", null)).get("totalElements").asInt());
        assertEquals(1, tree(call("GET", "?q=0901234568&active=true", null)).get("totalElements").asInt());
        assertEquals(1, tree(call("GET", "?q=%25", null)).get("totalElements").asInt());
        assertEquals(0, tree(call("GET", "?q=_", null)).get("totalElements").asInt());
        assertEquals(0, tree(call("GET", "?page=99", null)).get("content").size());
    }

    @Test void rejectsInvalidInputWithSafeErrors() throws Exception {
        for (String invalid : List.of(CUSTOMER.replace(" Nguyễn An ", " "), CUSTOMER.replace("0901234567", "abc"),
                CUSTOMER.replace(" AN@EXAMPLE.COM ", "bad email"), CUSTOMER.replace("true", "null"),
                CUSTOMER.replace(" Nguyễn An ", "a".repeat(151)), "{}", "{broken", "null")) {
            var r = call("POST", "", invalid); assertEquals(400, r.statusCode(), r.body());
            assertTrue(tree(r).has("message")); assertFalse(r.body().contains("jdbc:"));
        }
        for (String query : List.of("?page=-1", "?size=0", "?size=101", "?page=abc", "?active=bad", "?q=" + "a".repeat(151)))
            assertEquals(400, call("GET", query, null).statusCode(), query);
        assertEquals(400, call("GET", "/abc", null).statusCode());
        assertEquals(0, customers.count());
    }

    @Test void addressCrudEnforcesCustomerOwnershipForEveryOperation() throws Exception {
        long owner = created("", CUSTOMER);
        long other = created("", CUSTOMER.replace("0901234567", "0901234568").replace(" AN@EXAMPLE.COM ", ""));
        String base = "/" + owner + "/addresses";
        long address = created(base, ADDRESS);
        var found = tree(call("GET", base + "/" + address, null));
        assertEquals(owner, found.get("customerId").asLong());
        assertEquals("123 Đường A", found.get("addressLine").asText());
        assertEquals(1, tree(call("GET", base, null)).size());
        assertEquals(200, call("PUT", base + "/" + address, ADDRESS.replace("123 Đường A", "456 Đường B")).statusCode());
        String wrong = "/" + other + "/addresses/" + address;
        assertEquals(404, call("GET", wrong, null).statusCode());
        assertEquals(404, call("PUT", wrong, ADDRESS).statusCode());
        assertEquals(404, call("DELETE", wrong, null).statusCode());
        assertEquals(400, call("POST", base, ADDRESS.replace("Bến Thành", " ")).statusCode());
        assertEquals(400, call("POST", base, ADDRESS.replace("0901234567", "123")).statusCode());
        assertEquals(204, call("DELETE", base + "/" + address, null).statusCode());
        assertEquals(404, call("GET", base + "/" + address, null).statusCode());
        assertEquals(404, call("GET", "/999999/addresses", null).statusCode());
        assertEquals(404, call("POST", "/999999/addresses", ADDRESS).statusCode());
    }

    @Test void inactiveCustomerKeepsAddressesButCannotAddOrUpdateThem() throws Exception {
        long id = created("", CUSTOMER); String base = "/" + id + "/addresses";
        long address = created(base, ADDRESS); call("DELETE", "/" + id, null);
        assertEquals(200, call("GET", base + "/" + address, null).statusCode());
        assertEquals(409, call("POST", base, ADDRESS).statusCode());
        assertEquals(409, call("PUT", base + "/" + address, ADDRESS).statusCode());
        assertEquals(1, addresses.count());
        call("PUT", "/" + id, CUSTOMER);
        assertEquals(200, call("PUT", base + "/" + address, ADDRESS).statusCode());
    }

    @Test void concurrentDuplicateCreatesExactlyOneCustomer() throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            var start = new CountDownLatch(1);
            Callable<Integer> create = () -> { start.await(); return call("POST", "", CUSTOMER).statusCode(); };
            var a = pool.submit(create); var b = pool.submit(create); start.countDown();
            assertEquals(List.of(201, 409), List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS)).stream().sorted().toList());
            assertEquals(1, customers.count());
        }
    }

    @Test void corsAllowsConfiguredFrontendOnly() throws Exception {
        for (String origin : List.of("http://localhost:5173", "https://untrusted.example")) {
            var r = client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/customers"))
                    .header("Origin", origin).header("Access-Control-Request-Method", "POST")
                    .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
            if (origin.contains("localhost")) assertEquals(origin, r.headers().firstValue("Access-Control-Allow-Origin").orElse(""));
            else assertTrue(r.headers().firstValue("Access-Control-Allow-Origin").isEmpty());
        }
    }
}
