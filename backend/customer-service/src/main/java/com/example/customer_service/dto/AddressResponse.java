package com.example.customer_service.dto;

import com.example.customer_service.entity.CustomerAddress;

public record AddressResponse(Long id, Long customerId, String recipientName, String phone,
                              String addressLine, String ward, String province) {
    public static AddressResponse from(CustomerAddress a) {
        return new AddressResponse(a.getId(), a.getCustomer().getId(), a.getRecipientName(), a.getPhone(),
                a.getAddressLine(), a.getWard(), a.getProvince());
    }
}
