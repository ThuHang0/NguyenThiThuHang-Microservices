package com.example.customer_service.dto;

import com.example.customer_service.entity.Customer;

public record CustomerResponse(Long id, String fullName, String phone, String email, boolean active) {
    public static CustomerResponse from(Customer c) {
        return new CustomerResponse(c.getId(), c.getFullName(), c.getPhone(), c.getEmail(), c.getActive());
    }
}
