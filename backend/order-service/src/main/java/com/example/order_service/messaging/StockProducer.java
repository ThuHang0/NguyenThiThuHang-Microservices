package com.example.order_service.messaging;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import com.example.order_service.config.StockRabbitMQConfig;
import com.example.order_service.dto.StockDeductionMessage;

@Component
public class StockProducer {

    private final RabbitTemplate rabbitTemplate;

    public StockProducer(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void send(StockDeductionMessage message) {
        rabbitTemplate.convertAndSend(
                StockRabbitMQConfig.STOCK_EXCHANGE,
                StockRabbitMQConfig.STOCK_ROUTING_KEY,
                message
        );

        System.out.println(
                "StockProducer - Đã gọi gửi yêu cầu tồn kho cho đơn #"
                        + message.orderId()
        );
    }
}