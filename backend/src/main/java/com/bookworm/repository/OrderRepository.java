package com.bookworm.repository;

import com.bookworm.entity.Order;
import com.bookworm.entity.OrderStatus;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface OrderRepository extends JpaRepository<Order, Integer> {

    Page<Order> findByUserId(Integer userId, Pageable pageable);

    Page<Order> findByUserIdAndStatus(Integer userId, OrderStatus status, Pageable pageable);

    Optional<Order> findByIdAndUserId(Integer id, Integer userId);

    /** Row lock used by cancel/pay so concurrent requests on the same order are serialised. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Order> findForUpdateByIdAndUserId(Integer id, Integer userId);
}
