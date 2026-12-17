package com.example.inventory_service;

import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class InventoryApiTests {
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.example.inventory_service.messaging.StockResultProducer results;
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    private final HttpClient client = HttpClient.newHttpClient();
    private final JsonMapper json = new JsonMapper();
    private static final HttpServer product = productServer();
    private static final ExecutorService stubThreads = Executors.newCachedThreadPool();
    static { product.setExecutor(stubThreads); product.start(); }
    private static HttpServer productServer() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/api/products/", exchange -> {
                long id = Long.parseLong(exchange.getRequestURI().getPath().substring("/api/products/".length()));
                int status = id == 404 ? 404 : id == 503 ? 503 : 200;
                String body = id == 404 || id == 503 ? "{\"message\":\"private database secret\"}"
                        : id == 501 ? "{broken" : id == 502 ? "{\"id\":502}" : "{\"id\":" + id + ",\"name\":\"Điện thoại mẫu\",\"active\":true,\"quantity\":20,\"price\":19990000}";
                if (id == 504) try { Thread.sleep(5500); } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
                try { exchange.sendResponseHeaders(status, bytes.length); exchange.getResponseBody().write(bytes); }
                finally { exchange.close(); }
            });
            return server;
        } catch (Exception ex) { throw new IllegalStateException(ex); }
    }
    @DynamicPropertySource static void productUrl(DynamicPropertyRegistry r) {
        r.add("services.product.url", () -> "http://127.0.0.1:" + product.getAddress().getPort());
    }
    @AfterAll static void stopStub() { product.stop(0); stubThreads.shutdownNow(); }
    @Test void resultPublishFailureRedeliversWithoutDeductingAgain() throws Exception {
        stock(1, 10);
        org.mockito.Mockito.doThrow(new org.springframework.amqp.AmqpException("broker unavailable"))
                .doNothing().when(results).send(org.mockito.ArgumentMatchers.any());
        assertThrows(org.springframework.amqp.AmqpException.class, () -> consumer.deduct(deduction(991, 2)));
        balance(1, 8, 0);
        consumer.deduct(deduction(991, 2));
        balance(1, 8, 0);
        org.mockito.Mockito.verify(results, org.mockito.Mockito.times(2)).send(
                org.mockito.ArgumentMatchers.argThat(m -> m.result().equals("DEDUCTED")));
    }
    @Test void rejectedDeductionReportsFailureAndCanBeRetried() throws Exception {
        stock(1, 1);
        consumer.deduct(deduction(992, 2));
        balance(1, 1, 0);
        org.mockito.Mockito.verify(results).send(org.mockito.ArgumentMatchers.argThat(m -> m.result().equals("REJECTED")));
    }
    @BeforeEach void clean() {
        jdbc.update("delete from processed_stock_order_items");
        jdbc.update("delete from processed_stock_orders"); jdbc.update("delete from stock_items");
    }
    private HttpResponse<String> call(String method, String path, String body) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/" + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .build(), HttpResponse.BodyHandlers.ofString());
    }
    private JsonNode tree(HttpResponse<String> r) { return json.readTree(r.body()); }
    private String line(long productId, int quantity) { return "{\"productId\":" + productId + ",\"quantity\":" + quantity + "}"; }
    private String operation(String... items) { return "{\"items\":[" + String.join(",", items) + "]}"; }
    private String reservation(long order, String... items) { return "{\"orderId\":" + order + ",\"items\":[" + String.join(",", items) + "]}"; }
    private void stock(long id, int qty) throws Exception {
        var r = call("POST", "stock-items", "{\"productId\":" + id + ",\"onHand\":" + qty + ",\"active\":true}");
        assertEquals(201, r.statusCode(), r.body());
    }
    private void balance(long id, int onHand, int reserved) throws Exception {
        var r = call("GET", "stock-items/" + id, null); assertEquals(200, r.statusCode(), r.body()); var s = tree(r);
        assertEquals(onHand, s.get("onHand").asInt()); assertEquals(reserved, s.get("reserved").asInt());
        assertEquals(onHand - reserved, s.get("available").asInt());
    }
    private void status(HttpResponse<String> r, int code, String status) {
        assertEquals(code, r.statusCode(), r.body()); assertEquals(status, tree(r).get("status").asText());
    }

    @Test void stockCrudFiltersPaginationAndSoftDelete() throws Exception {
        stock(1, 20); stock(2, 3);
        assertEquals(409, call("POST", "stock-items", "{\"productId\":1,\"onHand\":99,\"active\":true}").statusCode());
        balance(1, 20, 0);
        var page = tree(call("GET", "stock-items?page=0&size=1", null));
        assertEquals(2, page.get("totalElements").asInt()); assertEquals(2, page.get("totalPages").asInt());
        assertEquals(1, page.get("content").size());
        assertEquals(1, tree(call("GET", "stock-items?productIds=2,99", null)).get("totalElements").asInt());
        assertEquals(1, tree(call("GET", "stock-items?lowStock=true", null)).get("totalElements").asInt());
        assertEquals(1, tree(call("GET", "stock-items?lowStock=false", null)).get("totalElements").asInt());
        assertEquals(200, call("PUT", "stock-items/1", "{\"onHand\":30,\"active\":true}").statusCode());
        balance(1, 30, 0);
        assertEquals(204, call("DELETE", "stock-items/1", null).statusCode());
        assertFalse(tree(call("GET", "stock-items/1", null)).get("active").asBoolean());
        assertEquals(1, tree(call("GET", "stock-items?active=false", null)).get("totalElements").asInt());
        assertEquals(200, call("PUT", "stock-items/1", "{\"onHand\":30,\"active\":true}").statusCode());
        assertEquals(404, call("GET", "stock-items/99", null).statusCode());
        assertEquals(404, call("PUT", "stock-items/99", "{\"onHand\":0,\"active\":true}").statusCode());
        assertEquals(404, call("DELETE", "stock-items/99", null).statusCode());
    }

    @Test void invalidInputRejectedBeforeChangingStock() throws Exception {
        for (String body : List.of("{}", "null", "{bad", "{\"productId\":0,\"onHand\":1,\"active\":true}",
                "{\"productId\":1,\"onHand\":-1,\"active\":true}", "{\"productId\":1,\"onHand\":2147483648,\"active\":true}"))
            assertEquals(400, call("POST", "stock-items", body).statusCode(), body);
        for (String query : List.of("?page=-1", "?size=101", "?size=0", "?active=abc", "?productIds=0", "?productIds=a", "?productIds="))
            assertEquals(400, call("GET", "stock-items" + query, null).statusCode(), query);
        assertEquals(400, call("GET", "stock-items/-1", null).statusCode());
        for (String body : List.of(reservation(0, line(1, 1)), reservation(1), reservation(1, line(1, 0)),
                reservation(1, line(1, 1001)), "{\"orderId\":1,\"items\":[null]}"))
            assertEquals(400, call("POST", "stock-reservations", body).statusCode(), body);
        assertEquals(409, call("POST", "stock-reservations", reservation(1, line(1,1), line(1,1))).statusCode());
        assertEquals(400, call("GET", "stock-reservations/0", null).statusCode());
        assertEquals(0, jdbc.queryForObject("select count(*) from stock_items", Integer.class));
    }

    @Test void productFailureTimeoutAndMalformedResponseDoNotCreateRowsOrLeakDetails() throws Exception {
        for (long id : List.of(404L, 503L, 501L, 502L, 504L)) {
            var r = call("POST", "stock-items", "{\"productId\":" + id + ",\"onHand\":10,\"active\":true}");
            assertEquals(id == 404 ? 404 : id == 501 || id == 502 ? 502 : 503, r.statusCode(), r.body());
            assertTrue(tree(r).has("message")); assertFalse(r.body().contains("private database secret"));
        }
        assertEquals(0, jdbc.queryForObject("select count(*) from stock_items", Integer.class));
    }

    @Test void reservationDeductionAndRestorationAreIdempotent() throws Exception {
        stock(1, 20); String row = line(1, 3);
        status(call("POST", "stock-reservations", reservation(10, row)), 201, "RESERVED"); balance(1, 20, 3);
        status(call("POST", "stock-reservations", reservation(10, row)), 200, "RESERVED"); balance(1, 20, 3);
        status(call("GET", "stock-reservations/10", null), 200, "RESERVED");
        status(call("POST", "stock-reservations/10/deduct", operation(row)), 200, "DEDUCTED"); balance(1,17,0);
        status(call("POST", "stock-reservations/10/deduct", operation(row)), 200, "DEDUCTED"); balance(1,17,0);
        status(call("POST", "stock-reservations", reservation(10, row)), 200, "DEDUCTED"); balance(1,17,0);
        status(call("POST", "stock-reservations/10/release", operation(row)), 200, "RELEASED"); balance(1,20,0);
        status(call("POST", "stock-reservations/10/release", operation(row)), 200, "RELEASED"); balance(1,20,0);
        status(call("POST", "stock-reservations/10/deduct", operation(row)), 200, "RELEASED"); balance(1,20,0);
        assertEquals(409, call("POST", "stock-reservations", reservation(10, row)).statusCode());
    }

    @Test void releaseReservedAndCancellationBeforeReservationNeverInventStock() throws Exception {
        stock(1, 20); String row = line(1, 3);
        call("POST", "stock-reservations", reservation(11, row));
        status(call("POST", "stock-reservations/11/release", operation(row)), 200, "RELEASED"); balance(1,20,0);
        status(call("POST", "stock-reservations/12/release", operation(row)), 200, "RELEASED"); balance(1,20,0);
        assertEquals(409, call("POST", "stock-reservations", reservation(12, row)).statusCode());
        status(call("POST", "stock-reservations/12/deduct", operation(row)), 200, "RELEASED"); balance(1,20,0);
        assertEquals(404, call("POST", "stock-reservations/99/deduct", operation(row)).statusCode());
    }

    @Test void multiItemShortageOrMissingRowRollsBackAllReservations() throws Exception {
        stock(1, 10); stock(2, 1);
        assertEquals(409, call("POST", "stock-reservations", reservation(20,line(1,3),line(2,2))).statusCode());
        balance(1,10,0); balance(2,1,0);
        assertEquals(404, call("GET", "stock-reservations/20", null).statusCode());
        assertEquals(404, call("POST", "stock-reservations", reservation(20,line(1,3),line(99,1))).statusCode());
        balance(1,10,0);
        status(call("POST", "stock-reservations", reservation(20,line(2,1),line(1,3))),201,"RESERVED");
        status(call("POST", "stock-reservations", reservation(20,line(1,3),line(2,1))),200,"RESERVED");
    }

    @Test void sameOrderDifferentItemsCannotChangePreviouslyProcessedStock() throws Exception {
        stock(1,10); stock(2,10); call("POST","stock-reservations",reservation(30,line(1,2)));
        assertEquals(409,call("POST","stock-reservations",reservation(30,line(1,3))).statusCode());
        assertEquals(409,call("POST","stock-reservations/30/deduct",operation(line(2,2))).statusCode());
        assertEquals(409,call("POST","stock-reservations/30/release",operation(line(1,3))).statusCode());
        balance(1,10,2); balance(2,10,0);
        call("POST","stock-reservations/30/deduct",operation(line(1,2)));
        assertEquals(409,call("POST","stock-reservations/30/deduct",operation(line(1,3))).statusCode());
        balance(1,8,0);
    }

    @Test void stockAdjustmentCannotConsumeReservedQuantityButInactiveStockCanSettleOrRestore() throws Exception {
        stock(1,10); call("POST","stock-reservations",reservation(40,line(1,4)));
        assertEquals(409,call("PUT","stock-items/1","{\"onHand\":3,\"active\":true}").statusCode());
        balance(1,10,4); call("DELETE","stock-items/1",null);
        assertEquals(409,call("POST","stock-reservations",reservation(41,line(1,1))).statusCode());
        status(call("POST","stock-reservations/40/deduct",operation(line(1,4))),200,"DEDUCTED"); balance(1,6,0);
        status(call("POST","stock-reservations/40/release",operation(line(1,4))),200,"RELEASED"); balance(1,10,0);
    }

    @Test void restoreOverflowRollsBackWholeOrderAndPreservesDeductedStatus() throws Exception {
        stock(1,10); stock(2,10);
        call("POST","stock-reservations",reservation(50,line(1,2),line(2,2)));
        call("POST","stock-reservations/50/deduct",operation(line(1,2),line(2,2)));
        call("PUT","stock-items/2","{\"onHand\":2147483647,\"active\":true}");
        assertEquals(409,call("POST","stock-reservations/50/release",operation(line(1,2),line(2,2))).statusCode());
        balance(1,8,0); balance(2,Integer.MAX_VALUE,0);
        status(call("GET","stock-reservations/50",null),200,"DEDUCTED");
    }

    private List<Integer> race(List<Callable<Integer>> actions) throws Exception {
        try (var pool=Executors.newFixedThreadPool(actions.size())) {
            var start=new CountDownLatch(1); List<Future<Integer>> results=new ArrayList<>();
            for(var action:actions) results.add(pool.submit(() -> {start.await(); return action.call();}));
            start.countDown(); List<Integer> codes=new ArrayList<>();
            for(var result:results) codes.add(result.get(20,TimeUnit.SECONDS)); return codes;
        }
    }
    @Test void parallelOrdersCannotOversell() throws Exception {
        stock(1,5); List<Callable<Integer>> requests=new ArrayList<>();
        for(int i=1;i<=12;i++) { final int order=i; requests.add(() -> call("POST","stock-reservations",reservation(order,line(1,1))).statusCode()); }
        var codes=race(requests);
        assertEquals(5,Collections.frequency(codes,201)); assertEquals(7,Collections.frequency(codes,409)); balance(1,5,5);
    }
    @Test void concurrentSameOrderReservesOnlyOnceEvenForFirstInsert() throws Exception {
        stock(1,10); Callable<Integer> r=() -> call("POST","stock-reservations",reservation(60,line(1,3))).statusCode();
        var codes=race(List.of(r,r,r,r)); assertEquals(1,Collections.frequency(codes,201)); assertEquals(3,Collections.frequency(codes,200));
        balance(1,10,3);
    }
    @Test void concurrentCreationDoesNotOverwriteExistingStock() throws Exception {
        Callable<Integer> a=() -> call("POST","stock-items","{\"productId\":1,\"onHand\":7,\"active\":true}").statusCode();
        Callable<Integer> b=() -> call("POST","stock-items","{\"productId\":1,\"onHand\":9,\"active\":true}").statusCode();
        var codes=race(List.of(a,b)); assertTrue(codes.contains(201)); assertTrue(codes.contains(409));
        int count=tree(call("GET","stock-items/1",null)).get("onHand").asInt(); assertTrue(count==7 || count==9);
    }
    @Test void concurrentDeductAndReleaseRestoreStockExactlyOnce() throws Exception {
        stock(1,10); call("POST","stock-reservations",reservation(70,line(1,3)));
        var codes=race(List.of(
                () -> call("POST","stock-reservations/70/deduct",operation(line(1,3))).statusCode(),
                () -> call("POST","stock-reservations/70/release",operation(line(1,3))).statusCode()));
        assertEquals(List.of(200,200),codes); balance(1,10,0);
        status(call("GET","stock-reservations/70",null),200,"RELEASED");
    }
    @Test void databaseConstraintRejectsInvalidBalances() {
        stockSql(1,10,0);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update("update stock_items set reserved=11 where product_id=1"));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update("update stock_items set on_hand=-1 where product_id=1"));
    }
    private void stockSql(long id,int onHand,int reserved) {
        jdbc.update("insert into stock_items(product_id,on_hand,reserved,active) values(?,?,?,true)",id,onHand,reserved);
    }
    @Autowired com.example.inventory_service.messaging.StockConsumer consumer;
    @Autowired org.springframework.amqp.support.converter.JacksonJsonMessageConverter converter;
    private com.example.inventory_service.dto.StockDeductionMessage deduction(long id,int qty) {
        return new com.example.inventory_service.dto.StockDeductionMessage(id,List.of(
                new com.example.inventory_service.dto.StockDeductionMessage.Item(1L,qty)));
    }
    private com.example.inventory_service.dto.StockRestorationMessage restoration(long id,int qty) {
        return new com.example.inventory_service.dto.StockRestorationMessage(id,List.of(
                new com.example.inventory_service.dto.StockRestorationMessage.Item(1L,qty)));
    }
    @Test void legacyMessageWithoutReservationIsAtomicAndIdempotent() throws Exception {
        stock(1,10); consumer.deduct(deduction(80,2)); balance(1,8,0);
        consumer.deduct(deduction(80,2)); balance(1,8,0);
        consumer.deduct(deduction(80,3));
        org.mockito.Mockito.verify(results).send(org.mockito.ArgumentMatchers.argThat(m -> m.orderId()==80 && m.result().equals("REJECTED")));
        consumer.restore(restoration(80,2)); consumer.restore(restoration(80,2)); balance(1,10,0);
        consumer.deduct(deduction(80,2)); balance(1,10,0);
    }
    @Test void newReservedMessageAndCancellationBeforeMessageDoNotDeductTwice() throws Exception {
        stock(1,10); call("POST","stock-reservations",reservation(81,line(1,2)));
        consumer.deduct(deduction(81,2)); consumer.deduct(deduction(81,2)); balance(1,8,0);
        consumer.restore(restoration(82,3)); consumer.deduct(deduction(82,3)); balance(1,8,0);
    }
    @Test void migratedDeductedSnapshotPreventsOldQueuedMessageFromDeductingAgain() throws Exception {
        stock(1,8);
        jdbc.update("insert into processed_stock_orders(order_id,status,processed_at,updated_at) values(83,'DEDUCTED',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
        jdbc.update("insert into processed_stock_order_items(order_id,product_id,quantity) values(83,1,2)");
        consumer.deduct(deduction(83,2)); balance(1,8,0);
        consumer.restore(restoration(83,2)); balance(1,10,0);
        consumer.restore(restoration(83,2)); balance(1,10,0);
    }
    @Test void convertsOldOrderHeadersToLocalInventoryDto() {
        var properties=new org.springframework.amqp.core.MessageProperties();
        properties.setContentType("application/json");
        properties.setHeader("__TypeId__","com.example.order_service.dto.StockDeductionMessage");
        properties.setInferredArgumentType(com.example.inventory_service.dto.StockDeductionMessage.class);
        var message=new org.springframework.amqp.core.Message(
                "{\"orderId\":84,\"items\":[{\"productId\":1,\"quantity\":2}]}".getBytes(StandardCharsets.UTF_8),properties);
        assertEquals(deduction(84,2),converter.fromMessage(message));
    }
    @Test void consumerCannotStartBeforeVerifiedMigration() throws Exception {
        var db=org.mockito.Mockito.mock(JdbcTemplate.class);
        var registry=org.mockito.Mockito.mock(org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry.class);
        org.mockito.Mockito.when(db.queryForObject(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.eq(Integer.class))).thenReturn(0);
        var lifecycle=new com.example.inventory_service.config.StockConsumerLifecycle(true,db,registry);
        assertThrows(IllegalStateException.class,()->lifecycle.run(null));
        org.mockito.Mockito.verifyNoInteractions(registry);
    }

}
