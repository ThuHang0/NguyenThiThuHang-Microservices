package com.example.order_service.dto;

import java.math.BigDecimal;
import jakarta.validation.constraints.*;

public record CodPaymentRequest(
        @NotNull(message="Cần nhập số tiền đã thu")
        @DecimalMin(value="0.01", message="Số tiền thu phải lớn hơn 0")
        @Digits(integer=13, fraction=2, message="Số tiền tối đa 13 chữ số nguyên và 2 chữ số thập phân")
        BigDecimal amount) {}
