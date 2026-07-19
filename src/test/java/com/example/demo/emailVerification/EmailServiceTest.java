package com.example.demo.emailVerification;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailServiceTest {

    @Mock
    JavaMailSender mailSender;

    @InjectMocks
    EmailService emailService;

    @Test
    void sendGreetingEmail_removesHeaderBreakingCharactersFromLegacyUsername() throws Exception {
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(message);
        ReflectionTestUtils.setField(emailService, "from", "noreply@example.com");

        emailService.sendGreetingEmail(
                "recipient@example.com",
                "Aga\r\nBcc: victim@example.com"
        );

        assertThat(message.getSubject())
                .isEqualTo("Nice to meet you, AgaBcc: victim@example.com!")
                .doesNotContain("\r", "\n");
        verify(mailSender).send(message);
    }

    @Test
    void sanitizeUsernameForSubject_usesNeutralGreetingForControlOnlyLegacyValue() {
        assertThat(EmailService.sanitizeUsernameForSubject("\r\n\u0000"))
                .isEqualTo("there");
    }
}
