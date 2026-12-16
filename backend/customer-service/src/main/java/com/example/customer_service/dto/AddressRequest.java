package com.example.customer_service.dto;

import jakarta.validation.constraints.*;

public record AddressRequest(
        @NotBlank(message = "Tên người nhận không được để trống") @Size(max = 150) String recipientName,
        @NotBlank @Pattern(regexp = "0[0-9]{9}", message = "Số điện thoại gồm 10 chữ số, bắt đầu bằng 0") String phone,
        @NotBlank(message = "Địa chỉ không được để trống") @Size(max = 255) String addressLine,
        @NotBlank(message = "Phường/xã không được để trống") @Size(max = 100) String ward,
        @NotBlank(message = "Tỉnh/thành phố không được để trống") @Size(max = 100) String province) {
    public AddressRequest {
        recipientName = clean(recipientName); phone = clean(phone); addressLine = clean(addressLine);
        ward = clean(ward); province = clean(province);
    }
    private static String clean(String value) { return value == null ? null : value.strip(); }
}
