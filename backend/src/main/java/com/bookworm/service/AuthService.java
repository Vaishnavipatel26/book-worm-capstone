package com.bookworm.service;

import static com.bookworm.dto.UserDto.AuthResponse;
import static com.bookworm.dto.UserDto.LoginRequest;
import static com.bookworm.dto.UserDto.RegisterRequest;
import static com.bookworm.dto.UserDto.UserResponse;

import com.bookworm.entity.Role;
import com.bookworm.entity.User;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.UserRepository;
import com.bookworm.security.JwtService;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    /** Used to spend the same hashing time when the e-mail is unknown, so login timing does not reveal accounts. */
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.dummyHash = encoder.encode(randomSecret());
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "An account with this e-mail already exists");
        }
        User user = new User();
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setEmail(email);
        user.setPhone(request.phone());
        user.setPasswordHash(encoder.encode(request.password()));
        user.setGiftPoints(0);
        user.setRole(Role.REGISTERED);
        return respond(users.saveAndFlush(user));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = users.findByEmailIgnoreCase(request.email().trim()).orElse(null);
        String hash = user == null ? dummyHash : user.getPasswordHash();
        boolean passwordMatches = encoder.matches(request.password(), hash);
        if (user == null || !passwordMatches || user.getRole() != Role.REGISTERED) {
            throw ApiException.unauthorized("Invalid e-mail or password");
        }
        return respond(user);
    }

    /**
     * "Continue as guest". The schema ties carts to a users row, so a guest is a users row with role GUEST,
     * a placeholder e-mail on the reserved ".invalid" TLD and an unusable random password.
     */
    @Transactional
    public AuthResponse guest() {
        User user = new User();
        user.setFirstName("Guest");
        user.setLastName("User");
        user.setEmail("guest-" + UUID.randomUUID() + "@guest.bookworm.invalid");
        user.setPasswordHash(encoder.encode(randomSecret()));
        user.setGiftPoints(0);
        user.setRole(Role.GUEST);
        return respond(users.saveAndFlush(user));
    }

    private AuthResponse respond(User user) {
        JwtService.IssuedToken token = jwt.issue(user);
        return new AuthResponse(token.value(), "Bearer", token.expiresInSeconds(), user.getRole(),
                UserResponse.from(user));
    }

    private static String randomSecret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
