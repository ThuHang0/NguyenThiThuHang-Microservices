package com.example.order_service;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.example.order_service.client.ProductClient;
import com.example.order_service.config.StockRabbitMQConfig;
import com.example.order_service.dto.OrderItemRequest;
import com.example.order_service.dto.OrderRequest;
import com.example.order_service.dto.ProductResponse;
import com.example.order_service.dto.StockDeductionMessage;
import com.example.order_service.dto.StockRestorationMessage;
import com.example.order_service.repository.OrderRepository;
import com.example.order_service.service.OrderService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest
class StockPublicationTests {

    @Autowired com.example.order_service.service.StockResultService stockResults;
    @Autowired OrderService orders;
    @Autowired OrderRepository repository;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoBean ProductClient productClient;
    @MockitoBean com.example.order_service.client.CustomerClient customerClient;
    @MockitoBean com.example.order_service.client.InventoryClient inventoryClient;
    @MockitoBean RabbitTemplate rabbitTemplate;

    private OrderRequest request;

    @BeforeEach
    void prepareProducts() {
        when(customerClient.delivery(1L, 10L)).thenReturn(new com.example.order_service.client.CustomerClient.DeliverySnapshot(
                1L, 10L, "Khách kiểm tra message", "0901234567", "Địa chỉ kiểm tra"));
        when(productClient.getById(1L)).thenReturn(
                new ProductResponse(1L, "Điện thoại A", new BigDecimal("100.10"), 10, true));
        when(productClient.getById(2L)).thenReturn(
                new ProductResponse(2L, "Điện thoại B", new BigDecimal("20.25"), 10, true));
        request = new OrderRequest(1L, 10L, null,
                List.of(new OrderItemRequest(1L, 3), new OrderItemRequest(2L, 2)));
    }

    @Test
    void publishesOnlyAfterOrderCommits() {
        var transaction = new TransactionTemplate(transactionManager);
        var result = transaction.execute(status -> {
            var order = orders.createOrder(request);
            verifyNoInteractions(rabbitTemplate);
            return order;
        });

        assertNotNull(result);
        assertTrue(repository.existsById(result.id()));
        var expected = new StockDeductionMessage(result.id(), List.of(
                new StockDeductionMessage.Item(1L, 3), new StockDeductionMessage.Item(2L, 2)));
        verify(rabbitTemplate, times(1)).convertAndSend(
                StockRabbitMQConfig.STOCK_EXCHANGE, StockRabbitMQConfig.STOCK_ROUTING_KEY, expected);
    }

    @Test
    void rollbackDoesNotPublishMessage() {
        var transaction = new TransactionTemplate(transactionManager);
        Long id = transaction.execute(status -> {
            var order = orders.createOrder(request);
            status.setRollbackOnly();
            return order.id();
        });

        assertNotNull(id);
        assertFalse(repository.existsById(id));
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void invalidProductDoesNotSaveOrPublish() {
        long countBefore = repository.count();
        when(productClient.getById(2L)).thenReturn(
                new ProductResponse(2L, "Điện thoại B", new BigDecimal("20.25"), 1, false));

        assertThrows(ResponseStatusException.class, () -> orders.createOrder(request));
        assertEquals(countBefore, repository.count());
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void duplicateProductDoesNotSaveOrPublish() {
        long countBefore = repository.count();
        var duplicate = new OrderRequest(1L, 10L, null,
                List.of(new OrderItemRequest(1L, 1), new OrderItemRequest(1L, 2)));

        assertThrows(ResponseStatusException.class, () -> orders.createOrder(duplicate));
        assertEquals(countBefore, repository.count());
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void cancellationPublishesAfterCommitOnlyOnce() {
        var order = orders.createOrder(request);
        clearInvocations(rabbitTemplate);
        var transaction = new TransactionTemplate(transactionManager);
        transaction.executeWithoutResult(status -> {
            orders.updateStatus(order.id(), "CANCELLED");
            verifyNoInteractions(rabbitTemplate);
        });
        orders.updateStatus(order.id(), "CANCELLED");
        var expected = new StockRestorationMessage(order.id(), List.of(
                new StockRestorationMessage.Item(1L, 3), new StockRestorationMessage.Item(2L, 2)));
        verify(rabbitTemplate, times(1)).convertAndSend(
                StockRabbitMQConfig.STOCK_EXCHANGE, StockRabbitMQConfig.RESTORE_ROUTING_KEY, expected);
        assertEquals("CANCELLED", orders.getDetail(order.id()).status());
    }

    @Test
    void rolledBackCancellationDoesNotPublishRestoration() {
        var order = orders.createOrder(request);
        clearInvocations(rabbitTemplate);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            orders.updateStatus(order.id(), "CANCELLED");
            status.setRollbackOnly();
        });
        verifyNoInteractions(rabbitTemplate);
        assertEquals("PENDING", orders.getDetail(order.id()).status());
    }

    @Test
    void completedOrderCannotBeCancelledOrPublishRestoration() {
        var order = orders.createOrder(request);
        orders.updateStatus(order.id(), "CONFIRMED");
        stockResults.accept(new com.example.order_service.dto.StockResultMessage(order.id(), "DEDUCT", "DEDUCTED", null,
                List.of(new com.example.order_service.dto.StockResultMessage.Item(1L, 3), new com.example.order_service.dto.StockResultMessage.Item(2L, 2))));
        orders.updateStatus(order.id(), "SHIPPING");
        orders.collectCod(order.id(), new com.example.order_service.dto.CodPaymentRequest(order.totalAmount()));
        orders.updateStatus(order.id(), "COMPLETED");
        clearInvocations(rabbitTemplate);
        assertThrows(ResponseStatusException.class, () -> orders.updateStatus(order.id(), "CANCELLED"));
        verifyNoInteractions(rabbitTemplate);
        assertEquals("COMPLETED", orders.getDetail(order.id()).status());
    }

    @Test
    void confirmedOrderCanBeCancelled() {
        var order = orders.createOrder(request);
        orders.updateStatus(order.id(), "CONFIRMED");
        clearInvocations(rabbitTemplate);
        assertEquals("CANCELLED", orders.updateStatus(order.id(), "CANCELLED").status());
        verify(rabbitTemplate).convertAndSend(eq(StockRabbitMQConfig.STOCK_EXCHANGE),
                eq(StockRabbitMQConfig.RESTORE_ROUTING_KEY), any(StockRestorationMessage.class));
    }

    @Test
    void simultaneousCancellationRequestsPublishOneRestoration() throws Exception {
        var order = orders.createOrder(request);
        clearInvocations(rabbitTemplate);
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        try {
            var first = executor.submit(() -> { start.await(); return orders.updateStatus(order.id(), "CANCELLED"); });
            var second = executor.submit(() -> { start.await(); return orders.updateStatus(order.id(), "CANCELLED"); });
            start.countDown();
            assertEquals("CANCELLED", first.get(20, java.util.concurrent.TimeUnit.SECONDS).status());
            assertEquals("CANCELLED", second.get(20, java.util.concurrent.TimeUnit.SECONDS).status());
        } finally { executor.shutdownNow(); }
        verify(rabbitTemplate, times(1)).convertAndSend(eq(StockRabbitMQConfig.STOCK_EXCHANGE),
                eq(StockRabbitMQConfig.RESTORE_ROUTING_KEY), any(StockRestorationMessage.class));
    }

    @Test
    void brokerFailureDoesNotUndoCommittedCancellation() {
        var order = orders.createOrder(request);
        clearInvocations(rabbitTemplate);
        doThrow(new AmqpConnectException(new java.net.ConnectException("Broker kiểm thử không chạy")))
                .when(rabbitTemplate).convertAndSend(eq(StockRabbitMQConfig.STOCK_EXCHANGE),
                        eq(StockRabbitMQConfig.RESTORE_ROUTING_KEY), any(StockRestorationMessage.class));
        assertEquals("CANCELLED", assertDoesNotThrow(
                () -> orders.updateStatus(order.id(), "CANCELLED")).status());
        assertEquals("CANCELLED", orders.getDetail(order.id()).status());
    }

    @Test
    void brokerFailureDoesNotReportAnAlreadyCommittedOrderAsFailed() {
        doThrow(new AmqpConnectException(new java.net.ConnectException("Broker kiểm thử không chạy")))
                .when(rabbitTemplate).convertAndSend(
                        eq(StockRabbitMQConfig.STOCK_EXCHANGE),
                        eq(StockRabbitMQConfig.STOCK_ROUTING_KEY), any(StockDeductionMessage.class));

        var result = assertDoesNotThrow(() -> orders.createOrder(request));
        assertTrue(repository.existsById(result.id()));
        assertEquals("PENDING", result.status());
        verify(rabbitTemplate).convertAndSend(
                eq(StockRabbitMQConfig.STOCK_EXCHANGE),
                eq(StockRabbitMQConfig.STOCK_ROUTING_KEY), any(StockDeductionMessage.class));
    }
    @Test void reservesInventoryBeforePublishingAndReleasesOnRollback() {
        var tx=new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> { orders.createOrder(request); status.setRollbackOnly(); });
        verify(inventoryClient).reserve(any(StockDeductionMessage.class));
        verify(inventoryClient).release(any(StockDeductionMessage.class));
        verifyNoInteractions(rabbitTemplate);
    }
    @Test void inventoryFailureRollsBackOrderAndDoesNotPublish() {
        long before=repository.count();
        doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"Inventory offline"))
                .when(inventoryClient).reserve(any());
        assertThrows(ResponseStatusException.class,()->orders.createOrder(request));
        assertEquals(before,repository.count()); verifyNoInteractions(rabbitTemplate);
        verify(inventoryClient).release(any());
    }
    @Test void cancellationDoesNotCommitWhenInventoryCannotBeChecked() {
        var order=orders.createOrder(request); clearInvocations(rabbitTemplate);
        doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"Inventory offline"))
                .when(inventoryClient).checkCancellation(order.id());
        assertThrows(ResponseStatusException.class,()->orders.updateStatus(order.id(),"CANCELLED"));
        assertEquals("PENDING",orders.getDetail(order.id()).status()); verifyNoInteractions(rabbitTemplate);
    }


    private com.example.order_service.dto.StockResultMessage result(Long id, String operation, String result) {
        return new com.example.order_service.dto.StockResultMessage(id, operation, result, "untrusted detail",
                List.of(new com.example.order_service.dto.StockResultMessage.Item(1L, 3), new com.example.order_service.dto.StockResultMessage.Item(2L, 2)));
    }
    @Test void waitsForStockBeforeShipping() {
        var order = orders.createOrder(request);
        assertEquals("RESERVED", order.inventoryStatus());
        orders.updateStatus(order.id(), "CONFIRMED");
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> orders.updateStatus(order.id(), "SHIPPING")).getStatusCode().value());
        stockResults.accept(result(order.id(), "DEDUCT", "DEDUCTED"));
        assertEquals("SHIPPING", orders.updateStatus(order.id(), "SHIPPING").status());
    }
    @Test void duplicateAndLateRejectionCannotDowngradeSuccess() {
        var order = orders.createOrder(request);
        stockResults.accept(result(order.id(), "DEDUCT", "DEDUCTED"));
        var updated = orders.getDetail(order.id()).inventoryUpdatedAt();
        stockResults.accept(result(order.id(), "DEDUCT", "DEDUCTED"));
        stockResults.accept(result(order.id(), "DEDUCT", "REJECTED"));
        var detail = orders.getDetail(order.id());
        assertEquals("DEDUCTED", detail.inventoryStatus()); assertNull(detail.inventoryError());
        assertEquals(updated, detail.inventoryUpdatedAt());
    }
    @Test void cancellationIgnoresLateDeductionAndRestorationIsTerminal() {
        var order = orders.createOrder(request);
        orders.updateStatus(order.id(), "CANCELLED");
        assertEquals("RELEASE_PENDING", orders.getDetail(order.id()).inventoryStatus());
        stockResults.accept(result(order.id(), "DEDUCT", "DEDUCTED"));
        stockResults.accept(result(order.id(), "DEDUCT", "REJECTED"));
        assertEquals("RELEASE_PENDING", orders.getDetail(order.id()).inventoryStatus());
        stockResults.accept(result(order.id(), "RESTORE", "REJECTED"));
        assertEquals("RELEASE_FAILED", orders.getDetail(order.id()).inventoryStatus());
        stockResults.accept(result(order.id(), "RESTORE", "RELEASED"));
        stockResults.accept(result(order.id(), "RESTORE", "REJECTED"));
        stockResults.accept(result(order.id(), "DEDUCT", "DEDUCTED"));
        assertEquals("RELEASED", orders.getDetail(order.id()).inventoryStatus());
        assertEquals("CANCELLED", orders.getDetail(order.id()).status());
    }
    @Test void lateDeductReplyCanReportAlreadyReleasedLedger() {
        var order = orders.createOrder(request);
        orders.updateStatus(order.id(), "CANCELLED");
        stockResults.accept(result(order.id(), "DEDUCT", "RELEASED"));
        assertEquals("RELEASED", orders.getDetail(order.id()).inventoryStatus());
    }
    @Test void rejectionExposesSafeMessageAndRetryUsesSameOrder() {
        var order = orders.createOrder(request);
        stockResults.accept(result(order.id(), "DEDUCT", "REJECTED"));
        assertEquals("DEDUCT_FAILED", orders.getDetail(order.id()).inventoryStatus());
        assertFalse(orders.getDetail(order.id()).inventoryError().contains("untrusted"));
        long count = repository.count(); clearInvocations(rabbitTemplate, inventoryClient);
        assertEquals("RESERVED", orders.retryInventory(order.id()).inventoryStatus());
        assertEquals(count, repository.count());
        verify(inventoryClient).reserve(argThat(m -> m.orderId().equals(order.id())));
        verify(rabbitTemplate).convertAndSend(eq(StockRabbitMQConfig.STOCK_EXCHANGE), eq("stock.deduct"), any(StockDeductionMessage.class));
        stockResults.accept(result(order.id(), "DEDUCT", "DEDUCTED"));
        clearInvocations(rabbitTemplate);
        orders.retryInventory(order.id()); verifyNoInteractions(rabbitTemplate);
    }
    @Test void cancelledRetryPublishesRestorationOnly() {
        var order = orders.createOrder(request); orders.updateStatus(order.id(), "CANCELLED");
        stockResults.accept(result(order.id(), "RESTORE", "REJECTED"));
        clearInvocations(rabbitTemplate, inventoryClient);
        assertEquals("RELEASE_PENDING", orders.retryInventory(order.id()).inventoryStatus());
        verify(inventoryClient).checkCancellation(order.id());
        verify(rabbitTemplate).convertAndSend(eq(StockRabbitMQConfig.STOCK_EXCHANGE), eq("stock.restore"), any(StockRestorationMessage.class));
    }
    @Test void mismatchedAndMalformedResultsAreRejectedWithoutChangingOrder() {
        var order = orders.createOrder(request);
        var wrong = new com.example.order_service.dto.StockResultMessage(order.id(), "DEDUCT", "DEDUCTED", null,
                List.of(new com.example.order_service.dto.StockResultMessage.Item(1L, 1)));
        assertThrows(IllegalArgumentException.class, () -> stockResults.accept(wrong));
        assertThrows(IllegalArgumentException.class, () -> stockResults.accept(result(order.id(), "RESTORE", "DEDUCTED")));
        assertThrows(IllegalArgumentException.class, () -> stockResults.accept(result(9999999999L, "DEDUCT", "DEDUCTED")));
        assertEquals("RESERVED", orders.getDetail(order.id()).inventoryStatus());
    }
    @Test void concurrentResultsAndCancellationDoNotLoseRestoreState() throws Exception {
        var order = orders.createOrder(request);
        var threads = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var a = threads.submit(() -> stockResults.accept(result(order.id(), "DEDUCT", "DEDUCTED")));
            var b = threads.submit(() -> orders.updateStatus(order.id(), "CANCELLED"));
            a.get(10, java.util.concurrent.TimeUnit.SECONDS); b.get(10, java.util.concurrent.TimeUnit.SECONDS);
        } finally { threads.shutdownNow(); }
        assertEquals("RELEASE_PENDING", orders.getDetail(order.id()).inventoryStatus());
    }

    private Long shippingOrder() {
        var order = orders.createOrder(request);
        stockResults.accept(result(order.id(), "DEDUCT", "DEDUCTED"));
        orders.updateStatus(order.id(), "CONFIRMED");
        orders.updateStatus(order.id(), "SHIPPING");
        return order.id();
    }
    private com.example.order_service.dto.CodPaymentRequest payment(Long id) {
        return new com.example.order_service.dto.CodPaymentRequest(orders.getDetail(id).totalAmount());
    }
    @Test void newOrderIsUnpaidCodAndCancelledOrderNeverCollects() {
        var created = orders.createOrder(request);
        assertEquals("COD", created.paymentMethod()); assertEquals("UNPAID", created.paymentStatus());
        assertEquals(0, created.paidAmount().signum()); assertNull(created.paidAt()); assertNull(created.completedAt());
        assertThrows(ResponseStatusException.class, () -> orders.collectCod(created.id(), payment(created.id())));
        orders.updateStatus(created.id(), "CONFIRMED");
        assertThrows(ResponseStatusException.class, () -> orders.collectCod(created.id(), payment(created.id())));
        orders.updateStatus(created.id(), "CANCELLED");
        assertEquals("CANCELLED", orders.getDetail(created.id()).paymentStatus());
        assertThrows(ResponseStatusException.class, () -> orders.collectCod(created.id(), payment(created.id())));
    }
    @Test void completionRequiresFullCodPaymentAndStoresCompletionTime() {
        Long id = shippingOrder();
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> orders.updateStatus(id, "COMPLETED")).getStatusCode().value());
        assertEquals("SHIPPING", orders.getDetail(id).status());
        clearInvocations(rabbitTemplate);
        var paid = orders.collectCod(id, payment(id));
        assertEquals("PAID", paid.paymentStatus()); assertNotNull(paid.paidAt()); assertEquals(paid.totalAmount(), paid.paidAmount());
        assertEquals("SHIPPING", paid.status()); assertNull(paid.completedAt());
        var completed = orders.updateStatus(id, "COMPLETED");
        assertNotNull(completed.completedAt()); assertEquals("PAID", completed.paymentStatus());
        assertFalse(completed.completedAt().isBefore(completed.paidAt()));
        verifyNoInteractions(rabbitTemplate); // Thu tiền/hoàn thành không trừ hay hoàn kho lần nữa.
    }
    @Test void wrongAmountCannotChangePaymentOrCompleteOrder() {
        Long id = shippingOrder();
        var request = new com.example.order_service.dto.CodPaymentRequest(payment(id).amount().subtract(BigDecimal.ONE));
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> orders.collectCod(id, request)).getStatusCode().value());
        assertEquals("UNPAID", orders.getDetail(id).paymentStatus()); assertNull(orders.getDetail(id).paidAt());
        orders.collectCod(id, payment(id));
        assertThrows(ResponseStatusException.class, () -> orders.collectCod(id, request));
        assertEquals(payment(id).amount(), orders.getDetail(id).paidAmount());
    }
    @Test void duplicateCollectionAndCompletionKeepOriginalTimestamps() {
        Long id = shippingOrder();
        var paid = orders.collectCod(id, payment(id));
        var duplicate = orders.collectCod(id, payment(id));
        assertEquals(paid.paidAt(), duplicate.paidAt());
        var completed = orders.updateStatus(id, "COMPLETED");
        var replay = orders.updateStatus(id, "COMPLETED");
        assertEquals(completed.completedAt(), replay.completedAt());
        assertEquals(paid.paidAt(), orders.collectCod(id, payment(id)).paidAt());
        assertThrows(ResponseStatusException.class, () -> orders.updateStatus(id, "CANCELLED"));
    }
    @Test void simultaneousCodRequestsRecordOneCollection() throws Exception {
        Long id = shippingOrder(); var request = payment(id);
        var threads = java.util.concurrent.Executors.newFixedThreadPool(2);
        var gate = new java.util.concurrent.CountDownLatch(1);
        try {
            var a = threads.submit(() -> { gate.await(); return orders.collectCod(id, request); });
            var b = threads.submit(() -> { gate.await(); return orders.collectCod(id, request); });
            gate.countDown();
            var first = a.get(10, java.util.concurrent.TimeUnit.SECONDS);
            var second = b.get(10, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(first.paidAt(), second.paidAt()); assertEquals(first.paidAmount(), second.paidAmount());
        } finally { threads.shutdownNow(); }
    }
    @Test void paymentRollbackDoesNotLeavePaidFlag() {
        Long id = shippingOrder();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            orders.collectCod(id, payment(id)); status.setRollbackOnly();
        });
        assertEquals("UNPAID", orders.getDetail(id).paymentStatus()); assertNull(orders.getDetail(id).paidAt());
        assertThrows(ResponseStatusException.class, () -> orders.updateStatus(id, "COMPLETED"));
    }
    @Test void unknownLegacyPaymentIsNotInvented() {
        Long id = shippingOrder();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            var jdbc = new org.springframework.jdbc.core.JdbcTemplate(
                ((org.springframework.orm.jpa.JpaTransactionManager) transactionManager).getDataSource());
            jdbc.update("update orders set payment_method='UNKNOWN', payment_status='UNKNOWN', paid_amount=null where id=?", id);
        });
        assertEquals("UNKNOWN", orders.getDetail(id).paymentStatus());
        assertThrows(ResponseStatusException.class, () -> orders.collectCod(id, payment(id)));
        assertThrows(ResponseStatusException.class, () -> orders.updateStatus(id, "COMPLETED"));
    }
    @Test void cannotCollectWhenStockHasBeenReleased() {
        Long id = shippingOrder();
        stockResults.accept(result(id, "RESTORE", "RELEASED"));
        assertThrows(ResponseStatusException.class, () -> orders.collectCod(id, payment(id)));
        assertEquals("UNPAID", orders.getDetail(id).paymentStatus());
    }
}
