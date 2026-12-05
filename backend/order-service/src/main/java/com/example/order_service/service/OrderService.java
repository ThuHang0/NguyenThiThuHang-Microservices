package com.example.order_service.service;

import java.math.BigDecimal;
import java.util.List;
import com.example.order_service.entity.*;
import com.example.order_service.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class OrderService {
    private final OrderRepository repository;
    public OrderService(OrderRepository repository) { this.repository=repository; }
    public List<Order> getAll() { return repository.findAll(); }
    public Order getById(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Không tìm thấy đơn hàng " + id));
    }
    public Order save(Long id, Order input) {
        Order order=id==null ? new Order() : getById(id);
        BigDecimal total=input.getItems().stream()
            .map(i -> i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantity())))
            .reduce(BigDecimal.ZERO,BigDecimal::add);
        if(total.precision()-total.scale()>13)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Tổng tiền vượt giới hạn lưu trữ");
        order.setCustomerName(input.getCustomerName().trim()); order.setPhone(input.getPhone());
        order.setAddress(input.getAddress().trim()); order.setNote(input.getNote()); order.setStatus(input.getStatus());
        order.getItems().clear();
        for(OrderItem inputItem:input.getItems()) {
            OrderItem item=new OrderItem();
            item.setProductId(inputItem.getProductId()); item.setProductName(inputItem.getProductName());
            item.setUnitPrice(inputItem.getUnitPrice()); item.setQuantity(inputItem.getQuantity());
            order.getItems().add(item);
        }
        order.setTotalAmount(total);
        return repository.save(order);
    }
    public void delete(Long id) { repository.delete(getById(id)); }
}
