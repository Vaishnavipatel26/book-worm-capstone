package com.bookworm.repository;

import com.bookworm.entity.Address;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AddressRepository extends JpaRepository<Address, Integer> {

    List<Address> findByUserIdOrderByIdAsc(Integer userId);

    Optional<Address> findByIdAndUserId(Integer id, Integer userId);
}
