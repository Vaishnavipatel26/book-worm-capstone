package com.bookworm.service;

import com.bookworm.config.PricingProperties;
import com.bookworm.dto.UserDto.GiftPointsResponse;
import com.bookworm.dto.UserDto.UpdateProfileRequest;
import com.bookworm.dto.UserDto.UserResponse;
import com.bookworm.entity.User;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.UserRepository;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository users;
    private final PricingProperties pricing;

    public UserService(UserRepository users, PricingProperties pricing) {
        this.users = users;
        this.pricing = pricing;
    }

    @Transactional(readOnly = true)
    public UserResponse profile(int userId) {
        return UserResponse.from(load(userId));
    }

    @Transactional
    public UserResponse updateProfile(int userId, UpdateProfileRequest request) {
        User user = load(userId);
        if (request.firstName() != null) {
            user.setFirstName(request.firstName().trim());
        }
        if (request.lastName() != null) {
            user.setLastName(request.lastName().trim());
        }
        if (request.phone() != null) {
            user.setPhone(request.phone());
        }
        return UserResponse.from(user);
    }

    @Transactional(readOnly = true)
    public GiftPointsResponse giftPoints(int userId) {
        int balance = load(userId).giftPointsBalance();
        BigDecimal value = pricing.giftPointValue();
        return new GiftPointsResponse(balance, value, value.multiply(BigDecimal.valueOf(balance)));
    }

    private User load(int userId) {
        return users.findById(userId).orElseThrow(() -> ApiException.unauthorized("Authentication required"));
    }
}
