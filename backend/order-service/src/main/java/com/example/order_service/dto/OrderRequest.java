package com.example.order_service.dto;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public record OrderRequest(
        @NotBlank(message = "Tên khách hàng không được để trống")
        @Size(max = 100)
        String customerName,

        @NotBlank(message = "Số điện thoại không được để trống")
        @Pattern(
                regexp = "[0-9+() -]{9,15}",
                message = "Số điện thoại không hợp lệ"
        )
        String phone,

        @NotBlank(message = "Địa chỉ không được để trống")
        @Size(max = 500)
        String address,

        @Size(max = 1000)
        String note,

        @NotEmpty(message = "Đơn hàng phải có sản phẩm")
        @Size(max = 100)
        List<@NotNull @Valid OrderItemRequest> items
) {}