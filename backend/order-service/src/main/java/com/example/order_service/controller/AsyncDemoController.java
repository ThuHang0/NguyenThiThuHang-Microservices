package com.example.order_service.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.order_service.service.EmailService;

@RestController
@RequestMapping("/api/demo")
public class AsyncDemoController {

    private final EmailService emailService;

    public AsyncDemoController(EmailService emailService) {
        this.emailService = emailService;
    }

    @PostMapping("/order")
    public String createOrder() throws InterruptedException {
        System.out.println("Bắt đầu đặt hàng");

        System.out.println(
                "Request Thread: " + Thread.currentThread().getName()
        );

        Thread.sleep(1000);

        System.out.println("Lưu đơn hàng thành công");

        emailService.sendEmail();

        System.out.println("Trả Response cho Client");

        return "Đặt hàng thành công";
    }
}