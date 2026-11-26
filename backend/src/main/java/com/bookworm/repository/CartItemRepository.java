package com.bookworm.repository;

import com.bookworm.entity.CartItem;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CartItemRepository extends JpaRepository<CartItem, Integer> {

    List<CartItem> findByUserIdOrderByIdAsc(Integer userId);

    Optional<CartItem> findByUserIdAndBookId(Integer userId, Integer bookId);

    Optional<CartItem> findByIdAndUserId(Integer id, Integer userId);
}
