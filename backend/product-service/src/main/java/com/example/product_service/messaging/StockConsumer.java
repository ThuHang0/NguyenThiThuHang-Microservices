package com.example.product_service.messaging;

import java.util.function.BooleanSupplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.example.product_service.config.StockRabbitMQConfig;
import com.example.product_service.dto.StockDeductionMessage;
import com.example.product_service.dto.StockRestorationMessage;
import com.example.product_service.service.StockService;

@Component
public class StockConsumer {

    private static final Logger log = LoggerFactory.getLogger(StockConsumer.class);
    private final StockService stockService;

    public StockConsumer(StockService stockService) {
        this.stockService = stockService;
    }

    @RabbitListener(queues = StockRabbitMQConfig.STOCK_QUEUE,
            messageConverter = "jsonMessageConverter")
    public void receive(StockDeductionMessage message) {
        handle(message == null ? null : message.orderId(),
                () -> stockService.deduct(message), "trừ tồn kho");
    }

    @RabbitListener(queues = StockRabbitMQConfig.RESTORE_QUEUE,
            messageConverter = "jsonMessageConverter")
    public void restore(StockRestorationMessage message) {
        handle(message == null ? null : message.orderId(),
                () -> stockService.restore(message), "hủy/hoàn tồn kho");
    }

    private void handle(Long orderId, BooleanSupplier work, String action) {
        try {
            log.info("StockConsumer - {} {} cho đơn #{}",
                    work.getAsBoolean() ? "Đã xử lý" : "Bỏ qua message đã xử lý", action, orderId);
        } catch (IllegalArgumentException ex) {
            log.warn("StockConsumer - Từ chối message {} cho đơn #{}: {}", action, orderId, ex.getMessage());
            throw new AmqpRejectAndDontRequeueException(ex.getMessage(), ex);
        }
    }
}
