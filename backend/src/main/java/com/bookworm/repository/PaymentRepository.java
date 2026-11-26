package com.bookworm.repository;

import com.bookworm.entity.Payment;
import com.bookworm.entity.PaymentStatus;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Integer> {

    List<Payment> findByOrderIdInOrderByIdAsc(Collection<Integer> orderIds);

    List<Payment> findByOrderIdOrderByIdAsc(Integer orderId);

    boolean existsByOrderIdAndStatus(Integer orderId, PaymentStatus status);
}
