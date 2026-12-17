package com.example.order_service.messaging;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import com.example.order_service.config.StockRabbitMQConfig;
import com.example.order_service.dto.StockResultMessage;
import com.example.order_service.service.StockResultService;

@Component
public class StockResultConsumer {
    private final StockResultService service;
    public StockResultConsumer(StockResultService service) { this.service = service; }
    @RabbitListener(id="order-stock-results", queues=StockRabbitMQConfig.RESULT_QUEUE,
            autoStartup="${app.stock.results-consumer.enabled:true}", messageConverter="jsonMessageConverter")
    public void receive(StockResultMessage message) {
        try { service.accept(message); }
        catch (IllegalArgumentException ex) {
            throw new AmqpRejectAndDontRequeueException("Từ chối kết quả kho sai dữ liệu", ex);
        }
        // Lỗi DB để broker giao lại; chỉ ACK sau khi lưu thành công.
    }
}
