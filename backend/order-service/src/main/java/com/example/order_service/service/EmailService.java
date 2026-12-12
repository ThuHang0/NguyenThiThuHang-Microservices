package com.example.order_service.service;

import org.springframework.stereotype.Service;

import com.example.order_service.dto.EmailMessage;

@Service
public class EmailService {

    // @Async
    public void sendEmail(EmailMessage message)
            throws InterruptedException {

        System.out.println("Bắt đầu gửi Email");

        System.out.println(
                "Email Thread: " + Thread.currentThread().getName()
        );

        System.out.println("Mã đơn hàng: " + message.orderId());
        System.out.println("Người nhận: " + message.to());
        System.out.println("Tiêu đề: " + message.subject());
        System.out.println("Nội dung: " + message.content());

        Thread.sleep(5000);

        System.out.println("Mô phỏng gửi Email thành công");
    }
}