package com.example.demo.emailVerification;

import com.example.demo.outbox.OutboxEventService;
import com.example.demo.user.User;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
public class VerificationService {

    private final EmailTokenRepository tokenRepository;
    private final OutboxEventService outboxEventService;
    private final String frontendBaseUrl;
    private final long resendCooldownSeconds;

    public VerificationService(
            EmailTokenRepository tokenRepository,
            OutboxEventService outboxEventService,
            @Value("${app.frontend-base-url:http://localhost:5173}") String frontendBaseUrl,
            @Value("${app.verification.resend-cooldown-seconds:60}")
            long resendCooldownSeconds
    ) {
        this.tokenRepository = tokenRepository;
        this.outboxEventService = outboxEventService;
        this.frontendBaseUrl = frontendBaseUrl.replaceAll("/+$", "");
        if (resendCooldownSeconds < 1) {
            throw new IllegalArgumentException(
                    "app.verification.resend-cooldown-seconds must be positive"
            );
        }
        this.resendCooldownSeconds = resendCooldownSeconds;
    }

    @Transactional
    public void sendVerificationEmail(User user) {

        tokenRepository.deleteByUserId(user.getId());

        String token = UUID.randomUUID().toString();

        EmailToken emailToken =
                new EmailToken(
                        token,
                        user,
                        Instant.now().plus(24, ChronoUnit.HOURS)
                );

        tokenRepository.save(emailToken);

        String verificationLink =
                frontendBaseUrl + "/auth/verify?token=" + token;

        String email = user.getEmail();

        outboxEventService.saveEmailVerificationEvent(email, verificationLink);
    }

    @Transactional
    public void resendVerificationEmail(User user) {
        if (user.isEmailVerified()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Email is already verified"
            );
        }

        Instant now = Instant.now();
        tokenRepository.findByUser_Id(user.getId()).ifPresent(token -> {
            Instant nextAllowedAt = token.getCreatedAt()
                    .plusSeconds(resendCooldownSeconds);
            if (nextAllowedAt.isAfter(now)) {
                throw new ResponseStatusException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "Wait before requesting another verification email"
                );
            }
        });

        sendVerificationEmail(user);
    }

    @Transactional
    public void verifyEmail(String token) {

        EmailToken emailToken =
                tokenRepository.findByToken(token)
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Invalid token"
                                ));

        if (emailToken.getExpiresAt()
                .isBefore(Instant.now())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Token expired"
            );
        }

        User user = emailToken.getUser();

        if (user.isEmailVerified()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Email already verified"
            );
        }

        user.setEmailVerified(true);

        tokenRepository.delete(emailToken);

        String email = user.getEmail();
        String username = user.getUsername();

        outboxEventService.saveGreetingEmailEvent(email, username);
    }
}
