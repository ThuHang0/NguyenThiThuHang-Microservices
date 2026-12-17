package com.example.inventory_service.messaging;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.example.inventory_service.config.StockRabbitMQConfig;
import com.example.inventory_service.dto.*;
import com.example.inventory_service.service.ReservationService;

@Component
public class StockConsumer {
    private static final Logger log = LoggerFactory.getLogger(StockConsumer.class);
    private final ReservationService service;
    public StockConsumer(ReservationService service) { this.service = service; }
    @RabbitListener(id = "inventory-deduct", queues = StockRabbitMQConfig.STOCK_QUEUE,
            autoStartup = "false", messageConverter = "jsonMessageConverter")
    public void deduct(StockDeductionMessage message) {
        handle(() -> service.deductMessage(message));
    }
    @RabbitListener(id = "inventory-restore", queues = StockRabbitMQConfig.RESTORE_QUEUE,
            autoStartup = "false", messageConverter = "jsonMessageConverter")
    public void restore(StockRestorationMessage message) {
        handle(() -> service.restoreMessage(message));
    }
    private void handle(Runnable work) {
        try { work.run(); }
        catch (ResponseStatusException ex) {
            log.warn("Từ chối message kho: {}", ex.getReason());
            throw new AmqpRejectAndDontRequeueException("Message tồn kho không hợp lệ", ex);
        }
        // Lỗi kết nối/khóa DB không ACK: broker có thể giao lại; idempotency bảo vệ số lượng.
    }
}
