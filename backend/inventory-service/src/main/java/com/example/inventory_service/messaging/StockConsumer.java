package com.example.inventory_service.messaging;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import com.example.inventory_service.config.StockRabbitMQConfig;
import com.example.inventory_service.dto.*;
import com.example.inventory_service.service.ReservationService;
import jakarta.validation.Validator;
import java.util.List;
import java.util.function.Supplier;

@Component
public class StockConsumer {
    private final ReservationService service;
    private final StockResultProducer results;
    private final Validator validator;
    public StockConsumer(ReservationService service, StockResultProducer results, Validator validator) {
        this.service = service; this.results = results; this.validator = validator;
    }
    @RabbitListener(id="inventory-deduct", queues=StockRabbitMQConfig.STOCK_QUEUE,
            autoStartup="false", messageConverter="jsonMessageConverter")
    public void deduct(StockDeductionMessage message) {
        validate(message);
        handle(message.orderId(), "DEDUCT", message.items().stream()
                .map(item -> new StockResultMessage.Item(item.productId(), item.quantity())).toList(),
                () -> service.deductMessage(message));
    }
    @RabbitListener(id="inventory-restore", queues=StockRabbitMQConfig.RESTORE_QUEUE,
            autoStartup="false", messageConverter="jsonMessageConverter")
    public void restore(StockRestorationMessage message) {
        validate(message);
        handle(message.orderId(), "RESTORE", message.items().stream()
                .map(item -> new StockResultMessage.Item(item.productId(), item.quantity())).toList(),
                () -> service.restoreMessage(message));
    }
    private void validate(Object message) {
        if (message == null || !validator.validate(message).isEmpty())
            throw new AmqpRejectAndDontRequeueException("Message kho sai định dạng");
    }
    private void handle(Long orderId, String operation, List<StockResultMessage.Item> items,
            Supplier<ReservationResponse> work) {
        StockResultMessage result;
        try {
            // ReservationService dùng REQUIRES_NEW: thay đổi kho đã commit trước khi gửi kết quả.
            var reservation = work.get();
            result = new StockResultMessage(orderId, operation, reservation.status().name(), null, items);
        } catch (ResponseStatusException ex) {
            result = new StockResultMessage(orderId, operation, "REJECTED",
                    "Kho từ chối thao tác; kiểm tra tồn kho và dữ liệu đơn hàng.", items);
        }
        // ACK command chỉ sau publisher confirm. Nếu lỗi gửi, command được giao lại;
        // ledger idempotent bảo đảm không trừ/hoàn hai lần, kể cả khi DB đã commit.
        results.send(result);
    }
}
