package com.example.customer_service.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "customer_addresses")
public class CustomerAddress {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    public Long getId() { return id; }
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_customer_addresses_customer"))
    private Customer customer;
    public Customer getCustomer() { return customer; }
    public void setCustomer(Customer customer) { this.customer = customer; }
    @Column(nullable = false, length = 150)
    private String recipientName;
    public String getRecipientName() { return recipientName; }
    public void setRecipientName(String recipientName) { this.recipientName = recipientName; }
    @Column(nullable = false, length = 10)
    private String phone;
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    @Column(nullable = false, length = 255)
    private String addressLine;
    public String getAddressLine() { return addressLine; }
    public void setAddressLine(String addressLine) { this.addressLine = addressLine; }
    @Column(nullable = false, length = 100)
    private String ward;
    public String getWard() { return ward; }
    public void setWard(String ward) { this.ward = ward; }
    @Column(nullable = false, length = 100)
    private String province;
    public String getProvince() { return province; }
    public void setProvince(String province) { this.province = province; }
}
