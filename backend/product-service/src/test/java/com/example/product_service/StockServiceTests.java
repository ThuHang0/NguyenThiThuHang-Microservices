package com.example.product_service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.example.product_service.dto.StockDeductionMessage;
import com.example.product_service.dto.StockDeductionMessage.Item;
import com.example.product_service.dto.StockRestorationMessage;
import com.example.product_service.entity.Brand;
import com.example.product_service.entity.Category;
import com.example.product_service.entity.Product;
import com.example.product_service.messaging.StockConsumer;
import com.example.product_service.repository.BrandRepository;
import com.example.product_service.repository.CategoryRepository;
import com.example.product_service.repository.ProcessedStockOrderRepository;
import com.example.product_service.repository.ProductRepository;
import com.example.product_service.service.StockService;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class StockServiceTests {

    private static final AtomicLong ORDER_IDS = new AtomicLong(10000);

    @Autowired StockService service;
    @Autowired StockConsumer consumer;
    @Autowired ProductRepository products;
    @Autowired CategoryRepository categories;
    @Autowired BrandRepository brands;
    @Autowired ProcessedStockOrderRepository processedOrders;
    @Autowired JacksonJsonMessageConverter converter;
    @Autowired JdbcTemplate jdbc;

    private Category category;
    private Brand brand;

    @BeforeEach
    void createCatalog() {
        category = new Category();
        category.setName("Danh mục kiểm tra tồn kho");
        category = categories.saveAndFlush(category);
        brand = new Brand();
        brand.setName("Thương hiệu kiểm tra tồn kho");
        brand = brands.saveAndFlush(brand);
    }

    private Product product(int quantity) {
        Product product = new Product();
        product.setName("Điện thoại kiểm tra tồn kho");
        product.setSku("STOCK-" + UUID.randomUUID());
        product.setPrice(new BigDecimal("100.00"));
        product.setQuantity(quantity);
        product.setActive(true);
        product.setCategory(category);
        product.setBrand(brand);
        return products.saveAndFlush(product);
    }

    private StockDeductionMessage message(Item... items) {
        return new StockDeductionMessage(ORDER_IDS.incrementAndGet(), List.of(items));
    }

    private int quantity(Product product) {
        return products.findById(product.getId()).orElseThrow().getQuantity();
    }

    @Test
    void deductsOnceAndIgnoresRedelivery() {
        Product product = product(10);
        var message = message(new Item(product.getId(), 3));

        assertTrue(service.deduct(message));
        assertEquals(7, quantity(product));
        assertTrue(processedOrders.existsById(message.orderId()));
        assertFalse(service.deduct(message));
        assertEquals(7, quantity(product));
    }

    @Test
    void rollsBackAllItemsAndProcessingRecordThenAllowsRetry() {
        Product first = product(10);
        Product second = product(1);
        var message = message(new Item(first.getId(), 3), new Item(second.getId(), 2));

        assertThrows(IllegalArgumentException.class, () -> service.deduct(message));
        assertEquals(10, quantity(first));
        assertEquals(1, quantity(second));
        assertFalse(processedOrders.existsById(message.orderId()));

        second.setQuantity(5);
        products.saveAndFlush(second);
        assertTrue(service.deduct(message));
        assertEquals(7, quantity(first));
        assertEquals(3, quantity(second));
    }

    @Test
    void rejectsInvalidNestedDataAndEmptyMessagesWithoutChangingStock() {
        Product product = product(10);
        var invalid = List.of(
                message(new Item(product.getId(), 0)),
                message(new Item(product.getId(), 1001)),
                message(new Item(null, 1)),
                new StockDeductionMessage(ORDER_IDS.incrementAndGet(), List.of()));

        for (var message : invalid) {
            assertThrows(AmqpRejectAndDontRequeueException.class, () -> consumer.receive(message));
            assertFalse(processedOrders.existsById(message.orderId()));
        }
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> consumer.receive(null));
        assertEquals(10, quantity(product));
    }

    @Test
    void rejectsDuplicateProductLines() {
        Product product = product(10);
        var message = message(new Item(product.getId(), 1), new Item(product.getId(), 2));
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> consumer.receive(message));
        assertEquals(10, quantity(product));
        assertFalse(processedOrders.existsById(message.orderId()));
    }

    @Test
    void rejectsMissingAndInactiveProducts() {
        Product product = product(10);
        var missing = message(new Item(Long.MAX_VALUE, 1));
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> consumer.receive(missing));
        assertFalse(processedOrders.existsById(missing.orderId()));

        product.setActive(false);
        products.saveAndFlush(product);
        var inactive = message(new Item(product.getId(), 1));
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> consumer.receive(inactive));
        assertEquals(10, quantity(product));
        assertFalse(processedOrders.existsById(inactive.orderId()));
    }

    @Test
    void concurrentOrdersCannotDeductMoreThanAvailableStock() throws Exception {
        Product product = product(3);
        var first = message(new Item(product.getId(), 2));
        var second = message(new Item(product.getId(), 2));

        var results = together(() -> tryDeduct(first), () -> tryDeduct(second));
        assertEquals(1L, results.stream().filter(Boolean::booleanValue).count());
        assertEquals(1, quantity(product));
        assertNotEquals(processedOrders.existsById(first.orderId()),
                processedOrders.existsById(second.orderId()));
    }

    @Test
    void concurrentDuplicateDeliveriesAreAcknowledgedWithoutDoubleDeduction() throws Exception {
        Product product = product(10);
        var message = message(new Item(product.getId(), 3));

        together(() -> { consumer.receive(message); return true; },
                () -> { consumer.receive(message); return true; });

        assertEquals(7, quantity(product));
        assertTrue(processedOrders.existsById(message.orderId()));
    }

    @Test
    void convertsOrderServiceJsonToLocalDtoUsingListenerParameterType() {
        var expected = new StockDeductionMessage(123L, List.of(new Item(456L, 2)));
        var properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setHeader("__TypeId__", "com.example.order_service.dto.StockDeductionMessage");
        properties.setInferredArgumentType(StockDeductionMessage.class);
        var message = new Message("""
                {"orderId":123,"items":[{"productId":456,"quantity":2}]}
                """.getBytes(StandardCharsets.UTF_8), properties);

        assertEquals(expected, converter.fromMessage(message));
    }

    private StockRestorationMessage restoration(StockDeductionMessage message) {
        return new StockRestorationMessage(message.orderId(), message.items().stream()
                .map(item -> new StockRestorationMessage.Item(item.productId(), item.quantity()))
                .toList());
    }

    @Test
    void restoresOnlyOnceAndIgnoresLateDeduction() {
        Product product = product(10);
        var deduction = message(new Item(product.getId(), 3));
        assertTrue(service.deduct(deduction));
        assertEquals(7, quantity(product));
        assertTrue(service.restore(restoration(deduction)));
        assertEquals(10, quantity(product));
        assertFalse(service.restore(restoration(deduction)));
        assertFalse(service.deduct(deduction));
        assertEquals(10, quantity(product));
        assertTrue(processedOrders.findById(deduction.orderId()).orElseThrow().isCancelled());
    }

    @Test
    void cancellationBeforeDeductionDoesNotIncreaseOrLaterDecreaseStock() {
        Product product = product(10);
        var deduction = message(new Item(product.getId(), 3));
        assertTrue(service.restore(restoration(deduction)));
        assertFalse(service.deduct(deduction));
        assertFalse(service.restore(restoration(deduction)));
        assertEquals(10, quantity(product));
        assertFalse(processedOrders.findById(deduction.orderId()).orElseThrow().isDeducted());
    }

    @Test
    void concurrentDeductionAndCancellationLeaveOriginalStock() throws Exception {
        Product product = product(10);
        var deduction = message(new Item(product.getId(), 3));
        together(() -> { consumer.receive(deduction); return true; },
                () -> { consumer.restore(restoration(deduction)); return true; });
        assertEquals(10, quantity(product));
        assertTrue(processedOrders.findById(deduction.orderId()).orElseThrow().isCancelled());
    }

    @Test
    void concurrentDuplicateCancellationsDoNotDoubleRestore() throws Exception {
        Product product = product(10);
        var deduction = message(new Item(product.getId(), 3));
        service.deduct(deduction);
        together(() -> { consumer.restore(restoration(deduction)); return true; },
                () -> { consumer.restore(restoration(deduction)); return true; });
        assertEquals(10, quantity(product));
    }

    @Test
    void rejectsRestorationThatDoesNotMatchDeductedItems() {
        Product product = product(10);
        var deduction = message(new Item(product.getId(), 3));
        service.deduct(deduction);
        var mismatch = new StockRestorationMessage(deduction.orderId(),
                List.of(new StockRestorationMessage.Item(product.getId(), 5)));
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> consumer.restore(mismatch));
        assertEquals(7, quantity(product));
        assertFalse(processedOrders.findById(deduction.orderId()).orElseThrow().isCancelled());
        assertTrue(service.restore(restoration(deduction)));
        assertEquals(10, quantity(product));
    }

    @Test
    void acceptsReturnedStockForAnInactiveProduct() {
        Product product = product(10);
        var deduction = message(new Item(product.getId(), 3));
        service.deduct(deduction);
        var inactive = products.findById(product.getId()).orElseThrow();
        inactive.setActive(false);
        products.saveAndFlush(inactive);
        assertTrue(service.restore(restoration(deduction)));
        assertEquals(10, quantity(product));
    }

    @Test
    void restorationOverflowRollsBackEveryItemAndCancellationState() {
        Product first = product(10);
        Product second = product(Integer.MAX_VALUE);
        var deduction = message(new Item(first.getId(), 3), new Item(second.getId(), 1));
        service.deduct(deduction);
        var replenished = products.findById(second.getId()).orElseThrow();
        replenished.setQuantity(Integer.MAX_VALUE);
        products.saveAndFlush(replenished);
        assertThrows(IllegalArgumentException.class, () -> service.restore(restoration(deduction)));
        assertEquals(7, quantity(first));
        assertEquals(Integer.MAX_VALUE, quantity(second));
        assertFalse(processedOrders.findById(deduction.orderId()).orElseThrow().isCancelled());
    }

    @Test
    void supportsDeductionRecordsCreatedBeforeRestorationWasAdded() {
        Product product = product(7);
        var deduction = message(new Item(product.getId(), 3));
        jdbc.update("insert into processed_stock_orders (order_id, processed_at) values (?, CURRENT_TIMESTAMP)",
                deduction.orderId());
        assertTrue(service.restore(restoration(deduction)));
        assertFalse(service.restore(restoration(deduction)));
        assertEquals(10, quantity(product));
    }

    @Test
    void rejectsInvalidRestorationWithoutRecordingCancellation() {
        Product product = product(10);
        var invalid = new StockRestorationMessage(ORDER_IDS.incrementAndGet(),
                List.of(new StockRestorationMessage.Item(product.getId(), 0)));
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> consumer.restore(invalid));
        assertFalse(processedOrders.existsById(invalid.orderId()));
        var duplicate = new StockRestorationMessage(ORDER_IDS.incrementAndGet(),
                List.of(new StockRestorationMessage.Item(product.getId(), 1),
                        new StockRestorationMessage.Item(product.getId(), 2)));
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> consumer.restore(duplicate));
        assertFalse(processedOrders.existsById(duplicate.orderId()));
        assertEquals(10, quantity(product));
    }

    @Test
    void convertsRestorationJsonFromOrderServiceToLocalDto() {
        var expected = new StockRestorationMessage(123L,
                List.of(new StockRestorationMessage.Item(456L, 2)));
        var properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setHeader("__TypeId__", "com.example.order_service.dto.StockRestorationMessage");
        properties.setInferredArgumentType(StockRestorationMessage.class);
        var message = new Message("""
                {"orderId":123,"items":[{"productId":456,"quantity":2}]}
                """.getBytes(StandardCharsets.UTF_8), properties);
        assertEquals(expected, converter.fromMessage(message));
    }

    private boolean tryDeduct(StockDeductionMessage message) {
        try {
            return service.deduct(message);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private List<Boolean> together(Callable<Boolean> first, Callable<Boolean> second) throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var firstResult = executor.submit(() -> { start.await(); return first.call(); });
            var secondResult = executor.submit(() -> { start.await(); return second.call(); });
            start.countDown();
            return List.of(firstResult.get(20, TimeUnit.SECONDS), secondResult.get(20, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }
}
