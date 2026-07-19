package com.example.demo.auth;

import com.example.demo.auth.dto.request.LoginRequest;
import com.example.demo.auth.dto.request.RegisterRequest;
import com.example.demo.auth.dto.response.LoginResponse;
import com.example.demo.auth.dto.response.RegisterResponse;
import com.example.demo.emailVerification.VerificationService;
import com.example.demo.token.JwtService;
import com.example.demo.user.User;
import com.example.demo.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    UserRepository userRepository;

    @Mock
    PasswordEncoder passwordEncoder;

    @Mock
    JwtService jwtService;

    @Mock
    VerificationService verificationService;

    @InjectMocks
    AuthService authService;

    @Test
    void register_whenDataIsValid_savesUserAndSendsVerificationEmail() {
        RegisterRequest request = new RegisterRequest(
                "  Aga  ",
                "password123",
                "AGA@Example.COM  "
        );

        when(userRepository.existsByUsernameIgnoreCase("Aga")).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("aga@example.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("hashed-password");

        RegisterResponse response = authService.userRegister(request, "us");

        assertThat(response.username()).isEqualTo("Aga");
        assertThat(response.email()).isEqualTo("aga@example.com");

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());

        User savedUser = userCaptor.getValue();
        assertThat(savedUser.getUsername()).isEqualTo("Aga");
        assertThat(savedUser.getEmail()).isEqualTo("aga@example.com");
        assertThat(savedUser.getPasswordHash()).isEqualTo("hashed-password");
        assertThat(savedUser.getCountryCode()).isEqualTo("US");
        assertThat(savedUser.isEmailVerified()).isFalse();

        verify(verificationService).sendVerificationEmail(savedUser);
    }

    @Test
    void register_whenUsernameExists_throwsConflict() {
        RegisterRequest request = new RegisterRequest(
                "AgA",
                "password123",
                "aga@example.com"
        );

        when(userRepository.existsByUsernameIgnoreCase("AgA")).thenReturn(true);

        assertThatThrownBy(() -> authService.userRegister(request, "EE"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409 CONFLICT");

        verify(userRepository, never()).save(any());
        verify(verificationService, never()).sendVerificationEmail(any());
    }

    @Test
    void register_whenEmailExists_throwsConflict() {
        RegisterRequest request = new RegisterRequest(
                "aga",
                "password123",
                "AGA@EXAMPLE.COM"
        );

        when(userRepository.existsByUsernameIgnoreCase("aga")).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("aga@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.userRegister(request, "EE"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409 CONFLICT");

        verify(userRepository, never()).save(any());
        verify(verificationService, never()).sendVerificationEmail(any());
    }

    @Test
    void register_whenTrimmedUsernameIsTooShort_throwsBadRequest() {
        RegisterRequest request = new RegisterRequest(
                "  ab  ",
                "password123",
                "ab@example.com"
        );

        assertThatThrownBy(() -> authService.userRegister(request, "EE"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("400 BAD_REQUEST")
                .hasMessageContaining("after trimming");

        verifyNoInteractions(userRepository);
        verify(verificationService, never()).sendVerificationEmail(any());
    }

    @Test
    void register_whenUsernameContainsUnsupportedCharacters_throwsBadRequest() {
        RegisterRequest request = new RegisterRequest(
                "bad.name",
                "password123",
                "bad@example.com"
        );

        assertThatThrownBy(() -> authService.userRegister(request, "EE"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("400 BAD_REQUEST")
                .hasMessageContaining("ASCII letters");

        verifyNoInteractions(userRepository);
    }

    @Test
    void login_whenCredentialsAreValid_returnsBearerToken() {
        LoginRequest request = new LoginRequest("  aGa  ", "password123");
        User user = new User("Aga", "hashed-password", "aga@example.com", "EE");

        when(userRepository.findByUsernameIgnoreCase("aGa")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "hashed-password")).thenReturn(true);
        when(jwtService.generateToken(user)).thenReturn("jwt-token");

        LoginResponse response = authService.userLogin(request);

        assertThat(response.accessToken()).isEqualTo("jwt-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        verify(passwordEncoder, times(1))
                .matches("password123", "hashed-password");
    }

    @Test
    void login_acceptsLegacyUsernameCharactersAndStillIgnoresCase() {
        LoginRequest request = new LoginRequest("  naÏve.user  ", "password123");
        User user = new User("Naïve.User", "hashed-password", "legacy@example.com", "EE");

        when(userRepository.findByUsernameIgnoreCase("naÏve.user"))
                .thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "hashed-password")).thenReturn(true);
        when(jwtService.generateToken(user)).thenReturn("jwt-token");

        LoginResponse response = authService.userLogin(request);

        assertThat(response.accessToken()).isEqualTo("jwt-token");
        verify(passwordEncoder, times(1))
                .matches("password123", "hashed-password");
    }

    @Test
    void login_whenUsernameDoesNotExist_throwsUnauthorized() {
        LoginRequest request = new LoginRequest("missing", "password123");

        when(userRepository.findByUsernameIgnoreCase("missing")).thenReturn(Optional.empty());
        when(passwordEncoder.matches("password123", AuthService.DUMMY_PASSWORD_HASH))
                .thenReturn(false);

        assertThatThrownBy(() -> authService.userLogin(request))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("401 UNAUTHORIZED")
                .hasMessageContaining(AuthService.INVALID_CREDENTIALS_MESSAGE);

        verify(passwordEncoder, times(1))
                .matches("password123", AuthService.DUMMY_PASSWORD_HASH);
        verify(jwtService, never()).generateToken(any());
    }

    @Test
    void login_whenPasswordIsWrong_throwsUnauthorized() {
        LoginRequest request = new LoginRequest("AGA", "wrong-password");
        User user = new User("aga", "hashed-password", "aga@example.com", "EE");

        when(userRepository.findByUsernameIgnoreCase("AGA")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", "hashed-password")).thenReturn(false);

        assertThatThrownBy(() -> authService.userLogin(request))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("401 UNAUTHORIZED")
                .hasMessageContaining(AuthService.INVALID_CREDENTIALS_MESSAGE);

        verify(passwordEncoder, times(1))
                .matches("wrong-password", "hashed-password");
        verify(jwtService, never()).generateToken(any());
    }

    @Test
    void dummyPasswordHash_isAValidBcryptHash() {
        BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder();

        assertThat(bcrypt.matches("rooted-dummy-password", AuthService.DUMMY_PASSWORD_HASH))
                .isTrue();
    }
}
