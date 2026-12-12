package com.example.order_service.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.example.order_service.config.RabbitMQConfig;
import com.example.order_service.dto.EmailMessage;
import com.example.order_service.service.EmailService;

@Component
public class EmailConsumer {

    private final EmailService emailService;

    public EmailConsumer(EmailService emailService) {
        this.emailService = emailService;
    }

    @RabbitListener(
            queues = RabbitMQConfig.QUEUE_NAME,
            messageConverter = "jsonMessageConverter"
    )
    public void receiveMessage(EmailMessage message)
            throws InterruptedException {

        System.out.println(
                "Consumer - Nhận JSON, orderId: " + message.orderId()
        );

        System.out.println(
                "Consumer Thread: " + Thread.currentThread().getName()
        );

        emailService.sendEmail(message);
    }
}