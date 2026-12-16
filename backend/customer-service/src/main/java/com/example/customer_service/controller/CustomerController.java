package com.example.customer_service.controller;

import java.util.List;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import com.example.customer_service.dto.*;
import com.example.customer_service.service.CustomerService;

@RestController
@RequestMapping("/api/customers")
public class CustomerController {
    private final CustomerService service;
    public CustomerController(CustomerService service) { this.service = service; }

    @GetMapping
    public CustomerPageResponse list(@RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) Boolean active, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) { return service.list(q, active, page, size); }
    @GetMapping("/{id}")
    public CustomerResponse get(@PathVariable Long id) { return service.get(id); }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public CustomerResponse create(@Valid @RequestBody CustomerRequest body) { return service.save(null, body); }
    @PutMapping("/{id}")
    public CustomerResponse update(@PathVariable Long id, @Valid @RequestBody CustomerRequest body) { return service.save(id, body); }
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) { service.deactivate(id); }

    @GetMapping("/{id}/addresses")
    public List<AddressResponse> addresses(@PathVariable Long id) { return service.listAddresses(id); }
    @GetMapping("/{id}/addresses/{addressId}")
    public AddressResponse address(@PathVariable Long id, @PathVariable Long addressId) { return service.getAddress(id, addressId); }
    @PostMapping("/{id}/addresses") @ResponseStatus(HttpStatus.CREATED)
    public AddressResponse createAddress(@PathVariable Long id, @Valid @RequestBody AddressRequest body) { return service.saveAddress(id, null, body); }
    @PutMapping("/{id}/addresses/{addressId}")
    public AddressResponse updateAddress(@PathVariable Long id, @PathVariable Long addressId,
            @Valid @RequestBody AddressRequest body) { return service.saveAddress(id, addressId, body); }
    @DeleteMapping("/{id}/addresses/{addressId}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAddress(@PathVariable Long id, @PathVariable Long addressId) { service.deleteAddress(id, addressId); }
}
