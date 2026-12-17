package com.example.inventory_service.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StockRabbitMQConfig {
    public static final String RESULT_QUEUE = "hangmobile.order.stock.queue";
    @Bean public org.springframework.amqp.core.Declarables stockResultTopology() {
        Queue queue = new Queue(RESULT_QUEUE, true);
        return new org.springframework.amqp.core.Declarables(queue,
                BindingBuilder.bind(queue).to(stockExchange()).with("stock.deducted"),
                BindingBuilder.bind(queue).to(stockExchange()).with("stock.restored"),
                BindingBuilder.bind(queue).to(stockExchange()).with("stock.rejected"));
    }


    public static final String STOCK_EXCHANGE =
            "hangmobile.stock.exchange";

    public static final String STOCK_QUEUE =
            "hangmobile.stock.queue";

    public static final String STOCK_ROUTING_KEY =
            "stock.deduct";

    public static final String RESTORE_QUEUE = "hangmobile.stock.restore.queue";
    public static final String RESTORE_ROUTING_KEY = "stock.restore";

    @Bean
    public org.springframework.amqp.support.converter.JacksonJsonMessageConverter jsonMessageConverter() {
        return new org.springframework.amqp.support.converter.JacksonJsonMessageConverter("com.example.inventory_service.dto");
    }

    @Bean
    public org.springframework.amqp.rabbit.connection.ConnectionNameStrategy connectionNameStrategy() {
        return connectionFactory -> "inventory-service";
    }

    @Bean
    public Queue stockRestoreQueue() {
        return new Queue(RESTORE_QUEUE, true);
    }

    @Bean
    public Binding stockRestoreBinding() {
        return BindingBuilder.bind(stockRestoreQueue()).to(stockExchange())
                .with(RESTORE_ROUTING_KEY);
    }

    @Bean
    public DirectExchange stockExchange() {
        return new DirectExchange(
                STOCK_EXCHANGE,
                true,
                false
        );
    }

    @Bean
    public Queue stockQueue() {
        return new Queue(STOCK_QUEUE, true);
    }

    @Bean
    public Binding stockBinding() {
        return BindingBuilder
                .bind(stockQueue())
                .to(stockExchange())
                .with(STOCK_ROUTING_KEY);
    }
}
