package com.example.customer_service.dto;

import jakarta.validation.constraints.*;
import java.util.Locale;

public record CustomerRequest(
        @NotBlank(message = "Họ tên không được để trống") @Size(max = 150) String fullName,
        @NotBlank(message = "Số điện thoại không được để trống")
        @Pattern(regexp = "0[0-9]{9}", message = "Số điện thoại gồm 10 chữ số, bắt đầu bằng 0") String phone,
        @Email(message = "Email không hợp lệ") @Size(max = 254) String email,
        @NotNull(message = "Trạng thái hoạt động không được để trống") Boolean active) {
    public CustomerRequest {
        fullName = fullName == null ? null : fullName.strip();
        phone = phone == null ? null : phone.strip();
        email = email == null || email.isBlank() ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
