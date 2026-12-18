package com.example.customer_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;
import com.example.customer_service.entity.Customer;

public interface CustomerRepository extends JpaRepository<Customer, Long>, JpaSpecificationExecutor<Customer> {
    // MySQL/MariaDB XAMPP và H2 hỗ trợ FOR UPDATE; MariaDB không hỗ trợ FOR UPDATE OF alias.
    @Query(value = "select * from customers where id = :id for update", nativeQuery = true)
    Optional<Customer> findForUpdate(Long id);
    boolean existsByPhoneAndIdNot(String phone, Long id);
    boolean existsByEmailAndIdNot(String email, Long id);
}
