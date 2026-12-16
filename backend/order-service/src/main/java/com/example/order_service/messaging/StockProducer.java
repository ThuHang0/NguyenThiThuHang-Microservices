package com.example.order_service.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.example.order_service.config.StockRabbitMQConfig;
import com.example.order_service.dto.StockDeductionMessage;
import com.example.order_service.dto.StockRestorationMessage;

@Component
public class StockProducer {

    private static final Logger log = LoggerFactory.getLogger(StockProducer.class);

    private final RabbitTemplate rabbitTemplate;

    public StockProducer(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void afterOrderCommitted(StockDeductionMessage message) {
        try {
            send(message);
        } catch (AmqpException ex) {
            // Đơn đã commit: không báo lỗi tạo đơn khiến khách đặt lại và trùng đơn.
            // Bản lab này chưa có outbox để tự gửi lại khi broker gặp sự cố.
            log.error("Đơn #{} đã lưu nhưng chưa gửi được yêu cầu tồn kho; cần kiểm tra và gửi lại",
                    message.orderId(), ex);
        }
    }

    public void send(StockDeductionMessage message) {
        rabbitTemplate.convertAndSend(
                StockRabbitMQConfig.STOCK_EXCHANGE,
                StockRabbitMQConfig.STOCK_ROUTING_KEY,
                message
        );

        log.info("StockProducer - Đã gọi gửi yêu cầu tồn kho cho đơn #{}", message.orderId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void afterOrderCancelled(StockRestorationMessage message) {
        try {
            rabbitTemplate.convertAndSend(StockRabbitMQConfig.STOCK_EXCHANGE,
                    StockRabbitMQConfig.RESTORE_ROUTING_KEY, message);
            log.info("StockProducer - Đã gọi gửi yêu cầu hoàn kho cho đơn #{}", message.orderId());
        } catch (AmqpException ex) {
            log.error("Đơn #{} đã hủy nhưng chưa gửi được yêu cầu hoàn kho; cần kiểm tra và gửi lại",
                    message.orderId(), ex);
        }
    }
}
