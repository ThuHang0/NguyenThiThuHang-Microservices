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
import com.example.order_service.repository.OrderRepository;
import com.example.order_service.service.OrderService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest
class StockPublicationTests {

    @Autowired OrderService orders;
    @Autowired OrderRepository repository;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoBean ProductClient productClient;
    @MockitoBean RabbitTemplate rabbitTemplate;

    private OrderRequest request;

    @BeforeEach
    void prepareProducts() {
        when(productClient.getById(1L)).thenReturn(
                new ProductResponse(1L, "Điện thoại A", new BigDecimal("100.10"), 10, true));
        when(productClient.getById(2L)).thenReturn(
                new ProductResponse(2L, "Điện thoại B", new BigDecimal("20.25"), 10, true));
        request = new OrderRequest("Khách kiểm tra message", "0901234567", "Địa chỉ kiểm tra", null,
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
                new ProductResponse(2L, "Điện thoại B", new BigDecimal("20.25"), 1, true));

        assertThrows(ResponseStatusException.class, () -> orders.createOrder(request));
        assertEquals(countBefore, repository.count());
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void duplicateProductDoesNotSaveOrPublish() {
        long countBefore = repository.count();
        var duplicate = new OrderRequest("Khách kiểm tra", "0901234567", "Địa chỉ kiểm tra", null,
                List.of(new OrderItemRequest(1L, 1), new OrderItemRequest(1L, 2)));

        assertThrows(ResponseStatusException.class, () -> orders.createOrder(duplicate));
        assertEquals(countBefore, repository.count());
        verifyNoInteractions(rabbitTemplate);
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
}
