package com.example.inventory_service.config;

import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class StockConsumerLifecycle implements ApplicationRunner {
    private final boolean enabled;
    private final JdbcTemplate jdbc;
    private final RabbitListenerEndpointRegistry listeners;
    public StockConsumerLifecycle(@Value("${app.stock.consumer.enabled:true}") boolean enabled,
            JdbcTemplate jdbc, RabbitListenerEndpointRegistry listeners) {
        this.enabled = enabled; this.jdbc = jdbc; this.listeners = listeners;
    }
    @Override public void run(ApplicationArguments args) {
        if (!enabled) return;
        Integer count;
        try { count = jdbc.queryForObject("select count(*) from inventory_migrations where migration_key='product-stock-v1' and verified=1", Integer.class); }
        catch (org.springframework.dao.DataAccessException ex) {
            throw new IllegalStateException("Chưa chuyển dữ liệu kho. Chạy database/migrate_inventory.py trước khi bật Consumer.");
        }
        if (count == null || count != 1) throw new IllegalStateException("Snapshot kho chưa được đối chiếu, không khởi động Consumer");
        listeners.getListenerContainer("inventory-deduct").start();
        listeners.getListenerContainer("inventory-restore").start();
    }
}
