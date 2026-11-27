package com.bookworm.repository;

import com.bookworm.entity.Payment;
import com.bookworm.entity.PaymentStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, Integer> {

    List<Payment> findByOrderIdInOrderByIdAsc(Collection<Integer> orderIds);

    List<Payment> findByOrderIdOrderByIdAsc(Integer orderId);

    Optional<Payment> findByTransactionId(String transactionId);

    boolean existsByTransactionId(String transactionId);

    /** The open payment intent of an order, if any. */
    Optional<Payment> findFirstByOrderIdAndStatusOrderByIdDesc(Integer orderId, PaymentStatus status);

    /** Scalar lookup so the order can be locked before the payment entity is loaded. */
    @Query("select p.order.id from Payment p where p.transactionId = :transactionId")
    Optional<Integer> findOrderIdByTransactionId(@Param("transactionId") String transactionId);
}
