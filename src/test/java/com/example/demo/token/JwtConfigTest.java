package com.example.demo.token;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtConfigTest {

    private final JwtConfig jwtConfig = new JwtConfig();

    @Test
    void acceptsBase64SecretThatDecodesToAtLeast256Bits() {
        String secret = encodedSecret(32);

        assertThat(jwtConfig.jwtSecretKey(properties(secret)).getEncoded())
                .hasSize(32);
    }

    @Test
    void rejectsInvalidBase64WithoutEchoingTheSecret() {
        String invalidSecret = "not-base64!";

        assertThatThrownBy(() ->
                jwtConfig.jwtSecretKey(properties(invalidSecret)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("JWT secret must be valid Base64")
                .hasMessageNotContaining(invalidSecret);
    }

    @Test
    void rejectsDecodedSecretShorterThan256Bits() {
        assertThatThrownBy(() ->
                jwtConfig.jwtSecretKey(properties(encodedSecret(31))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("JWT secret must decode to at least 32 bytes");
    }

    private JwtProperties properties(String secret) {
        return new JwtProperties(secret, "rootedz-api", 60);
    }

    private String encodedSecret(int bytes) {
        return Base64.getEncoder().encodeToString(
                "a".repeat(bytes).getBytes(StandardCharsets.UTF_8)
        );
    }
}
