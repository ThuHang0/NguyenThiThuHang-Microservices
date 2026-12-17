package com.example.inventory_service;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.core.*;
import com.example.inventory_service.messaging.StockResultProducer;
import com.example.inventory_service.dto.StockResultMessage;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class StockResultProducerTests {
    private StockResultMessage message() { return new StockResultMessage(1L, "DEDUCT", "DEDUCTED", null, List.of(new StockResultMessage.Item(1L, 1))); }
    @Test void waitsForAck() {
        var rabbit = mock(RabbitTemplate.class);
        doAnswer(call -> {
            CorrelationData data = call.getArgument(3);
            data.getFuture().complete(new CorrelationData.Confirm(true, null)); return null;
        }).when(rabbit).convertAndSend(anyString(), eq("stock.deducted"), any(Object.class), any(CorrelationData.class));
        assertDoesNotThrow(() -> new StockResultProducer(rabbit).send(message()));
    }
    @Test void nackLeavesCommandForRedelivery() {
        var rabbit = mock(RabbitTemplate.class);
        doAnswer(call -> {
            CorrelationData data = call.getArgument(3);
            data.getFuture().complete(new CorrelationData.Confirm(false, "rejected")); return null;
        }).when(rabbit).convertAndSend(anyString(), anyString(), any(Object.class), any(CorrelationData.class));
        assertThrows(AmqpException.class, () -> new StockResultProducer(rabbit).send(message()));
    }
    @Test void unroutableReturnIsFailureEvenWithAck() {
        var rabbit = mock(RabbitTemplate.class);
        doAnswer(call -> {
            CorrelationData data = call.getArgument(3);
            data.setReturned(new ReturnedMessage(new Message(new byte[0]), 312, "NO_ROUTE", "exchange", "key"));
            data.getFuture().complete(new CorrelationData.Confirm(true, null)); return null;
        }).when(rabbit).convertAndSend(anyString(), anyString(), any(Object.class), any(CorrelationData.class));
        assertThrows(AmqpException.class, () -> new StockResultProducer(rabbit).send(message()));
    }
}
