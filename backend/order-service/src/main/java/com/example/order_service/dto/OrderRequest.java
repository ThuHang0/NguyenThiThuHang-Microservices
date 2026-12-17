package com.example.order_service.dto;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public record OrderRequest(
        @NotNull(message = "Phải chọn khách hàng") @Positive Long customerId,
        @NotNull(message = "Phải chọn địa chỉ giao hàng") @Positive Long addressId,
        @Size(max = 1000) String note,
        @NotEmpty(message = "Đơn hàng phải có sản phẩm") @Size(max = 100)
        List<@NotNull @Valid OrderItemRequest> items
) {}
