package com.example.demo.emailVerification;

import com.example.demo.outbox.OutboxEventService;
import com.example.demo.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VerificationServiceTest {

    @Mock
    EmailTokenRepository tokenRepository;

    @Mock
    OutboxEventService outboxEventService;

    @Mock
    User user;

    private VerificationService verificationService;

    @BeforeEach
    void setUp() {
        verificationService = new VerificationService(
                tokenRepository,
                outboxEventService,
                "https://rooted.example",
                60
        );
        when(user.getId()).thenReturn(7L);
    }

    @Test
    void resendCreatesAReplacementTokenAndOutboxEvent() {
        when(tokenRepository.findByUser_Id(7L)).thenReturn(Optional.empty());
        when(user.getEmail()).thenReturn("member@example.com");

        verificationService.resendVerificationEmail(user);

        verify(tokenRepository).deleteByUserId(7L);
        verify(tokenRepository).save(org.mockito.ArgumentMatchers.any(EmailToken.class));
        verify(outboxEventService).saveEmailVerificationEvent(
                eq("member@example.com"),
                contains("https://rooted.example/auth/verify?token=")
        );
    }

    @Test
    void resendEnforcesCooldownWithoutReplacingTheToken() throws Exception {
        EmailToken current = new EmailToken(
                "existing-token",
                user,
                Instant.now().plusSeconds(3600)
        );
        Field createdAt = EmailToken.class.getDeclaredField("createdAt");
        createdAt.setAccessible(true);
        createdAt.set(current, Instant.now());
        when(tokenRepository.findByUser_Id(7L)).thenReturn(Optional.of(current));

        assertThatThrownBy(() -> verificationService.resendVerificationEmail(user))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception -> {
                    assertThat(exception.getStatusCode().value())
                            .isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
                });

        verify(tokenRepository, never()).deleteByUserId(7L);
        verify(outboxEventService, never())
                .saveEmailVerificationEvent(
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.anyString()
                );
    }
}
