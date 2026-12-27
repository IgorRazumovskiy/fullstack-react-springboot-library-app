package com.luv2code.springbootlibrary.dao;

import com.luv2code.springbootlibrary.entity.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.rest.core.annotation.RestResource;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Payment findByUserEmail(String userEmail);

    // Locks the row, so concurrent requests can't use the same Stripe payment twice
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @RestResource(exported = false)
    Payment findWithLockByUserEmail(String userEmail);

}
