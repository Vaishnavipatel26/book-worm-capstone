package com.bookworm.controller;

import static com.bookworm.controller.ControllerTestSupport.mvc;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.dto.UserDto.AuthResponse;
import com.bookworm.dto.UserDto.LoginRequest;
import com.bookworm.dto.UserDto.RegisterRequest;
import com.bookworm.dto.UserDto.UserResponse;
import com.bookworm.entity.Role;
import com.bookworm.exception.ApiException;
import com.bookworm.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthService auth;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvc(new AuthController(auth));
    }

    private static AuthResponse authResponse(Role role) {
        return new AuthResponse("jwt-token", "Bearer", 3600, role,
                new UserResponse(1, "Ada", "Lovelace", "ada@example.com", null, role, 0, null));
    }

    @Test
    @DisplayName("POST /api/auth/register: 201 with the token and user")
    void registerReturnsCreated() throws Exception {
        when(auth.register(any(RegisterRequest.class))).thenReturn(authResponse(Role.REGISTERED));

        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"firstName":"Ada","lastName":"Lovelace","email":"ada@example.com",
                         "password":"correct-horse-battery"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").value("jwt-token"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.userType").value("REGISTERED"))
                .andExpect(jsonPath("$.user.email").value("ada@example.com"));
    }

    @Test
    @DisplayName("POST /api/auth/register: a short password and bad e-mail give 400 with field details")
    void registerValidatesInput() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"firstName":"Ada","lastName":"Lovelace","email":"not-an-email","password":"short"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[?(@.field=='password')]").exists())
                .andExpect(jsonPath("$.details[?(@.field=='email')]").exists());

        verifyNoInteractions(auth);
    }

    @Test
    @DisplayName("POST /api/auth/register: a taken e-mail gives 409 EMAIL_TAKEN")
    void registerDuplicateEmail() throws Exception {
        when(auth.register(any(RegisterRequest.class)))
                .thenThrow(ApiException.conflict("EMAIL_TAKEN", "An account with this e-mail already exists"));

        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"firstName":"Ada","lastName":"Lovelace","email":"ada@example.com",
                         "password":"correct-horse-battery"}"""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
    }

    @Test
    @DisplayName("POST /api/auth/login: 200 with a token for valid credentials")
    void loginSucceeds() throws Exception {
        when(auth.login(any(LoginRequest.class))).thenReturn(authResponse(Role.REGISTERED));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ada@example.com\",\"password\":\"correct-horse-battery\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("jwt-token"));
    }

    @Test
    @DisplayName("POST /api/auth/login: invalid credentials give a generic 401 body without internals")
    void loginInvalidCredentials() throws Exception {
        when(auth.login(any(LoginRequest.class))).thenThrow(ApiException.unauthorized("Invalid e-mail or password"));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ada@example.com\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Invalid e-mail or password"))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
    }

    @Test
    @DisplayName("POST /api/auth/login: a missing password gives 400 and the service is never called")
    void loginMissingPassword() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ada@example.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[0].field").value("password"));

        verifyNoInteractions(auth);
    }

    @Test
    @DisplayName("POST /api/auth/login: a malformed JSON body gives a generic 400")
    void loginMalformedJson() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("HTTP_400"));
    }

    @Test
    @DisplayName("POST /api/auth/guest: 200 with a GUEST token")
    void guest() throws Exception {
        when(auth.guest()).thenReturn(authResponse(Role.GUEST));

        mvc.perform(post("/api/auth/guest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userType").value("GUEST"));
    }
}
