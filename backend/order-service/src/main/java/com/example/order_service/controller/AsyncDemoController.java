package com.example.order_service.controller;

import org.springframework.web.bind.annotation.*;

import com.example.order_service.dto.EmailMessage;
import com.example.order_service.messaging.EmailProducer;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/demo")
public class AsyncDemoController {

    private final EmailProducer emailProducer;

    public AsyncDemoController(EmailProducer emailProducer) {
        this.emailProducer = emailProducer;
    }

    @PostMapping("/order")
    public String createOrder(
            @Valid @RequestBody EmailMessage message)
            throws InterruptedException {

        System.out.println("Bắt đầu đặt hàng");

        System.out.println(
                "Request Thread: " + Thread.currentThread().getName()
        );

        Thread.sleep(1000);

        System.out.println("Mô phỏng lưu đơn hàng thành công");

        // emailService.sendEmail();

        emailProducer.sendMessage(message);

        System.out.println("Trả Response cho Client");

        return "Đã gửi yêu cầu mô phỏng email vào RabbitMQ";
    }
}