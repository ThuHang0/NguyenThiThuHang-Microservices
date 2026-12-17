package com.example.inventory_service.messaging;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import com.example.inventory_service.config.StockRabbitMQConfig;
import com.example.inventory_service.dto.StockResultMessage;

@Component
public class StockResultProducer {
    private final RabbitTemplate rabbit;
    public StockResultProducer(RabbitTemplate rabbit) { this.rabbit = rabbit; }
    public void send(StockResultMessage message) {
        String key = switch (message.result()) {
            case "DEDUCTED" -> "stock.deducted";
            case "RELEASED" -> "stock.restored";
            default -> "stock.rejected";
        };
        var correlation = new CorrelationData(UUID.randomUUID().toString());
        rabbit.convertAndSend(StockRabbitMQConfig.STOCK_EXCHANGE, key, message, correlation);
        try {
            var confirm = correlation.getFuture().get(5, TimeUnit.SECONDS);
            if (!confirm.isAck() || correlation.getReturned() != null)
                throw new AmqpException("Broker chưa nhận kết quả kho vào queue");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AmqpException("Gián đoạn gửi kết quả kho", ex);
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException ex) {
            throw new AmqpException("Chưa xác nhận gửi kết quả kho", ex);
        }
    }
}
