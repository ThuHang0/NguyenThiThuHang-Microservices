package com.example.order_service.entity;
import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
@Entity
@Table(name = "orders")
public class Order {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    public Long getId() { return id; }
    // Nullable cho các đơn trước khi tích hợp Customer; đơn mới bắt buộc ID ở DTO.
    @Column(name="customer_id", updatable=false)
    private Long customerId;
    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long value) { this.customerId = value; }
    @Column(name="address_id", updatable=false)
    private Long addressId;
    public Long getAddressId() { return addressId; }
    public void setAddressId(Long value) { this.addressId = value; }
    @org.hibernate.annotations.Nationalized
    @Column(nullable=false, length=150, updatable=false)
    @NotBlank @Size(max=150)
    private String customerName;
    public String getCustomerName() { return customerName; }
    public void setCustomerName(String value) { this.customerName = value; }
    @Column(nullable=false, length=15, updatable=false)
    @NotBlank @Pattern(regexp="[0-9+() -]{9,15}", message="Số điện thoại không hợp lệ")
    private String phone;
    public String getPhone() { return phone; }
    public void setPhone(String value) { this.phone = value; }
    @org.hibernate.annotations.Nationalized
    @Column(nullable=false, length=500, updatable=false)
    @NotBlank @Size(max=500)
    private String address;
    public String getAddress() { return address; }
    public void setAddress(String value) { this.address = value; }
    @org.hibernate.annotations.Nationalized
    @Column(length=1000)
    @Size(max=1000)
    private String note;
    public String getNote() { return note; }
    public void setNote(String value) { this.note = value; }
    @Column(nullable=false, length=30, columnDefinition="varchar(30) default 'UNKNOWN'")
    private String inventoryStatus = "UNKNOWN";
    @org.hibernate.annotations.Nationalized
    @Column(length=300)
    private String inventoryError;
    private LocalDateTime inventoryUpdatedAt;
    public String getInventoryStatus() { return inventoryStatus; }
    public String getInventoryError() { return inventoryError; }
    public LocalDateTime getInventoryUpdatedAt() { return inventoryUpdatedAt; }
    public void updateInventory(String status, String error) {
        if (Objects.equals(inventoryStatus, status) && Objects.equals(inventoryError, error)) return;
        inventoryStatus = status; inventoryError = error; inventoryUpdatedAt = LocalDateTime.now();
    }
    @Column(nullable=false, length=20, columnDefinition="varchar(20) default 'UNKNOWN'")
    private String paymentMethod = "UNKNOWN";
    @Column(nullable=false, length=20, columnDefinition="varchar(20) default 'UNKNOWN'")
    private String paymentStatus = "UNKNOWN";
    @Column(precision=15, scale=2)
    private BigDecimal paidAmount;
    private LocalDateTime paidAt;
    private LocalDateTime completedAt;
    public String getPaymentMethod() { return paymentMethod; }
    public String getPaymentStatus() { return paymentStatus; }
    public BigDecimal getPaidAmount() { return paidAmount; }
    public LocalDateTime getPaidAt() { return paidAt; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public void initializeCod() { paymentMethod = "COD"; paymentStatus = "UNPAID"; paidAmount = BigDecimal.ZERO; }
    public void collectCod() { paymentStatus = "PAID"; paidAmount = totalAmount; paidAt = LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS); }
    public void cancelCod() { if ("COD".equals(paymentMethod)) paymentStatus = "CANCELLED"; }
    public void complete() { status = "COMPLETED"; completedAt = LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS); }
    @Column(nullable=false, length=20)
    @NotBlank @Pattern(regexp="PENDING|CONFIRMED|SHIPPING|COMPLETED|CANCELLED")
    private String status = "PENDING";
    public String getStatus() { return status; }
    public void setStatus(String value) { this.status = value; }
    @Column(nullable=false, updatable=false)
    private LocalDateTime createdAt = LocalDateTime.now();
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime value) { this.createdAt = value; }
    @Column(nullable=false, precision=15, scale=2)
    private BigDecimal totalAmount = BigDecimal.ZERO;
    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal value) { this.totalAmount = value; }
    @OneToMany(cascade=CascadeType.ALL, orphanRemoval=true, fetch=FetchType.EAGER) @JoinColumn(name="order_id", nullable=false)
    @NotEmpty @Size(max=100)
    private List<@NotNull @Valid OrderItem> items = new ArrayList<>();
    public List<OrderItem> getItems() { return items; }
    public void setItems(List<OrderItem> value) { this.items = value; }

}
