package com.example.customer_service.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "customers", uniqueConstraints = {
        @UniqueConstraint(name = "uk_customers_phone", columnNames = "phone"),
        @UniqueConstraint(name = "uk_customers_email", columnNames = "email")
})
public class Customer {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    public Long getId() { return id; }
    @Column(nullable = false, length = 150)
    private String fullName;
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    @Column(nullable = false, length = 10)
    private String phone;
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    @Column(length = 254)
    private String email;
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    @Column(nullable = false)
    private boolean active;
    public boolean getActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
