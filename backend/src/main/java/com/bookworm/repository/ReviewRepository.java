package com.bookworm.repository;

import com.bookworm.entity.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewRepository extends JpaRepository<Review, Integer> {

    Page<Review> findByBookId(Integer bookId, Pageable pageable);

    boolean existsByBookIdAndUserId(Integer bookId, Integer userId);
}
