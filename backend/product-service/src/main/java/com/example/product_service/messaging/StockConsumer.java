package com.example.product_service.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import com.example.product_service.config.StockRabbitMQConfig;
import com.example.product_service.dto.StockDeductionMessage;
import com.example.product_service.repository.ProcessedStockOrderRepository;
import com.example.product_service.service.StockService;

@Component
public class StockConsumer {

    private static final Logger log = LoggerFactory.getLogger(StockConsumer.class);

    private final StockService stockService;
    private final ProcessedStockOrderRepository processedOrders;

    public StockConsumer(StockService stockService,
            ProcessedStockOrderRepository processedOrders) {
        this.stockService = stockService;
        this.processedOrders = processedOrders;
    }

    @RabbitListener(queues = StockRabbitMQConfig.STOCK_QUEUE,
            messageConverter = "jsonMessageConverter")
    public void receive(StockDeductionMessage message) {
        try {
            boolean processed = stockService.deduct(message);
            log.info("StockConsumer - {} đơn #{}",
                    processed ? "Đã trừ tồn kho cho" : "Bỏ qua đơn đã xử lý",
                    message.orderId());
        } catch (DataIntegrityViolationException ex) {
            // StockService đã rollback trước khi kiểm tra bản ghi do Consumer khác tạo.
            if (message != null && message.orderId() != null
                    && processedOrders.existsById(message.orderId())) {
                log.info("StockConsumer - Bỏ qua message trùng cho đơn #{}", message.orderId());
                return;
            }
            throw ex;
        } catch (IllegalArgumentException ex) {
            log.warn("StockConsumer - Từ chối message cho đơn #{}: {}",
                    message == null ? null : message.orderId(), ex.getMessage());
            throw new AmqpRejectAndDontRequeueException(ex.getMessage(), ex);
        }
    }
}
