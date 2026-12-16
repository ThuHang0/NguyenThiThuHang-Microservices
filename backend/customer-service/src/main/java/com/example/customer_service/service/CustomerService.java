package com.example.customer_service.service;

import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.example.customer_service.dto.*;
import com.example.customer_service.entity.*;
import com.example.customer_service.repository.*;

@Service
@Transactional(readOnly = true)
public class CustomerService {
    private final CustomerRepository customers;
    private final CustomerAddressRepository addresses;

    public CustomerService(CustomerRepository customers, CustomerAddressRepository addresses) {
        this.customers = customers; this.addresses = addresses;
    }

    public CustomerPageResponse list(String q, Boolean active, int page, int size) {
        if (page < 0 || size < 1 || size > 100 || q.length() > 150)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Trang >= 0, kích thước 1–100, từ khóa tối đa 150 ký tự");
        String term = q.strip().toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_");
        Specification<Customer> filter = (root, query, cb) -> {
            var search = cb.or(cb.like(cb.lower(root.get("fullName")), "%" + term + "%", '!'),
                    cb.like(root.get("phone"), "%" + term + "%", '!'),
                    cb.like(cb.lower(root.get("email")), "%" + term + "%", '!'));
            return active == null ? search : cb.and(search, cb.equal(root.get("active"), active));
        };
        var result = customers.findAll(filter, PageRequest.of(page, size, Sort.by("id").descending()));
        return new CustomerPageResponse(result.getContent().stream().map(CustomerResponse::from).toList(),
                page, size, result.getTotalElements(), result.getTotalPages());
    }

    public CustomerResponse get(Long id) { return CustomerResponse.from(customer(id)); }

    @Transactional
    public CustomerResponse save(Long id, CustomerRequest request) {
        Customer c = id == null ? new Customer() : customerForUpdate(id);
        Long exclude = id == null ? -1L : id;
        if (customers.existsByPhoneAndIdNot(request.phone(), exclude)
                || (request.email() != null && customers.existsByEmailAndIdNot(request.email(), exclude)))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Số điện thoại hoặc email đã được sử dụng");
        c.setFullName(request.fullName()); c.setPhone(request.phone()); c.setEmail(request.email());
        c.setActive(request.active());
        return CustomerResponse.from(customers.saveAndFlush(c));
    }

    // Giữ mã khách/địa chỉ để đơn hàng vẫn tham chiếu được sau này.
    @Transactional
    public void deactivate(Long id) { customerForUpdate(id).setActive(false); }

    public List<AddressResponse> listAddresses(Long customerId) {
        customer(customerId);
        return addresses.findByCustomerIdOrderByIdAsc(customerId).stream().map(AddressResponse::from).toList();
    }

    public AddressResponse getAddress(Long customerId, Long addressId) {
        customer(customerId);
        return AddressResponse.from(address(customerId, addressId));
    }

    @Transactional
    public AddressResponse saveAddress(Long customerId, Long addressId, AddressRequest request) {
        Customer c = customerForUpdate(customerId);
        if (!c.getActive()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Khách hàng đã ngừng hoạt động");
        CustomerAddress a = addressId == null ? new CustomerAddress() : address(customerId, addressId);
        a.setCustomer(c); a.setRecipientName(request.recipientName()); a.setPhone(request.phone());
        a.setAddressLine(request.addressLine()); a.setWard(request.ward()); a.setProvince(request.province());
        return AddressResponse.from(addresses.saveAndFlush(a));
    }

    @Transactional
    public void deleteAddress(Long customerId, Long addressId) {
        customer(customerId); addresses.delete(address(customerId, addressId));
    }

    private Customer customer(Long id) {
        return customers.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy khách hàng " + id));
    }
    private Customer customerForUpdate(Long id) {
        return customers.findForUpdate(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy khách hàng " + id));
    }
    private CustomerAddress address(Long customerId, Long addressId) {
        return addresses.findByIdAndCustomerId(addressId, customerId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy địa chỉ thuộc khách hàng này"));
    }
}
