package com.bookworm.service;

import static com.bookworm.TestData.assertApiError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bookworm.TestData;
import com.bookworm.dto.UserDto.AuthResponse;
import com.bookworm.dto.UserDto.LoginRequest;
import com.bookworm.dto.UserDto.RegisterRequest;
import com.bookworm.entity.Role;
import com.bookworm.entity.User;
import com.bookworm.repository.UserRepository;
import com.bookworm.security.JwtService;
import com.bookworm.security.JwtService.IssuedToken;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String DUMMY_HASH = "dummy-hash";

    @Mock
    private UserRepository users;
    @Mock
    private PasswordEncoder encoder;
    @Mock
    private JwtService jwt;

    private AuthService auth;

    @BeforeEach
    void setUp() {
        // The AuthService constructor pre-computes a dummy hash (used to equalise login timing).
        lenient().when(encoder.encode(anyString())).thenReturn(DUMMY_HASH);
        auth = new AuthService(users, encoder, jwt);
    }

    // ---------------------------------------------------------------- register

    @Test
    @DisplayName("register: creates a REGISTERED user with a normalised e-mail and hashed password")
    void registerCreatesUser() {
        RegisterRequest request = new RegisterRequest(" Ada ", " Lovelace ", "  Ada@Example.COM ", "+911234567890",
                "a-very-long-password");
        when(users.existsByEmailIgnoreCase("ada@example.com")).thenReturn(false);
        when(encoder.encode("a-very-long-password")).thenReturn("hashed-pw");
        when(users.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User saved = inv.getArgument(0);
            saved.setId(5);
            return saved;
        });
        when(jwt.issue(any(User.class))).thenReturn(new IssuedToken("jwt-token", 3600));

        AuthResponse response = auth.register(request);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getFirstName()).isEqualTo("Ada");
        assertThat(saved.getValue().getLastName()).isEqualTo("Lovelace");
        assertThat(saved.getValue().getEmail()).isEqualTo("ada@example.com");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("hashed-pw");
        assertThat(saved.getValue().getRole()).isEqualTo(Role.REGISTERED);
        assertThat(saved.getValue().getGiftPoints()).isZero();

        assertThat(response.accessToken()).isEqualTo("jwt-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(3600);
        assertThat(response.userType()).isEqualTo(Role.REGISTERED);
        assertThat(response.user().id()).isEqualTo(5);
        assertThat(response.user().email()).isEqualTo("ada@example.com");
    }

    @Test
    @DisplayName("register: duplicate e-mail is rejected with 409 EMAIL_TAKEN and nothing is saved")
    void registerRejectsDuplicateEmail() {
        when(users.existsByEmailIgnoreCase("ada@example.com")).thenReturn(true);
        RegisterRequest request = new RegisterRequest("Ada", "Lovelace", "ADA@example.com", null,
                "a-very-long-password");

        assertApiError(() -> auth.register(request), HttpStatus.CONFLICT, "EMAIL_TAKEN");

        verify(users, never()).saveAndFlush(any(User.class));
        verifyNoInteractions(jwt);
    }

    // ------------------------------------------------------------------- login

    @Test
    @DisplayName("login: valid credentials return a bearer token")
    void loginSucceeds() {
        User user = TestData.user(7, Role.REGISTERED, 0);
        when(users.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(user));
        when(encoder.matches("correct-password", "stored-hash")).thenReturn(true);
        when(jwt.issue(user)).thenReturn(new IssuedToken("jwt-token", 3600));

        AuthResponse response = auth.login(new LoginRequest("  ada@example.com ", "correct-password"));

        assertThat(response.accessToken()).isEqualTo("jwt-token");
        assertThat(response.userType()).isEqualTo(Role.REGISTERED);
        assertThat(response.user().id()).isEqualTo(7);
    }

    @Test
    @DisplayName("login: wrong password is rejected with a generic 401 and no token is issued")
    void loginRejectsWrongPassword() {
        User user = TestData.user(7, Role.REGISTERED, 0);
        when(users.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(user));
        when(encoder.matches("wrong-password", "stored-hash")).thenReturn(false);

        assertApiError(() -> auth.login(new LoginRequest("ada@example.com", "wrong-password")),
                HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");

        verifyNoInteractions(jwt);
    }

    @Test
    @DisplayName("login: unknown e-mail gives the same 401 and still spends a hash comparison")
    void loginRejectsUnknownEmail() {
        when(users.findByEmailIgnoreCase("nobody@example.com")).thenReturn(Optional.empty());
        when(encoder.matches("any-password", DUMMY_HASH)).thenReturn(false);

        assertThatInvalidCredentials(() -> auth.login(new LoginRequest("nobody@example.com", "any-password")));

        // Timing-attack protection: the dummy hash is compared even though the account does not exist.
        verify(encoder).matches("any-password", DUMMY_HASH);
        verifyNoInteractions(jwt);
    }

    @Test
    @DisplayName("login: guest accounts can never log in, even with a matching password")
    void loginRejectsGuestAccounts() {
        User guest = TestData.user(9, Role.GUEST, 0);
        when(users.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(guest));
        when(encoder.matches("pw", "stored-hash")).thenReturn(true);

        assertThatInvalidCredentials(() -> auth.login(new LoginRequest("ada@example.com", "pw")));

        verifyNoInteractions(jwt);
    }

    // ------------------------------------------------------------------- guest

    @Test
    @DisplayName("guest: creates a GUEST user with a placeholder e-mail on the .invalid TLD")
    void guestCreatesGuestUser() {
        when(users.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User saved = inv.getArgument(0);
            saved.setId(11);
            return saved;
        });
        when(jwt.issue(any(User.class))).thenReturn(new IssuedToken("guest-token", 3600));

        AuthResponse response = auth.guest();

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo(Role.GUEST);
        assertThat(saved.getValue().getEmail()).startsWith("guest-").endsWith("@guest.bookworm.invalid");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo(DUMMY_HASH);
        assertThat(response.userType()).isEqualTo(Role.GUEST);
        assertThat(response.accessToken()).isEqualTo("guest-token");
    }

    private static void assertThatInvalidCredentials(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertApiError(call, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
    }
}
