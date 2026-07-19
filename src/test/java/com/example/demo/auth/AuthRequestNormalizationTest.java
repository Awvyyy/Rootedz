package com.example.demo.auth;

import com.example.demo.auth.dto.request.LoginRequest;
import com.example.demo.auth.dto.request.RegisterRequest;
import com.example.demo.user.dto.request.ChangeEmailRequest;
import com.example.demo.user.dto.request.ChangeUsernameRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.RecordComponent;

import static org.assertj.core.api.Assertions.assertThat;

class AuthRequestNormalizationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @Test
    void registerRequest_normalizesBeforeValidationAndHasNoCountryInput() {
        RegisterRequest request = new RegisterRequest(
                "  Aga  ",
                "password123",
                "  AGA@Example.COM  "
        );

        assertThat(request.username()).isEqualTo("Aga");
        assertThat(request.email()).isEqualTo("aga@example.com");
        assertThat(validator.validate(request)).isEmpty();
        assertThat(RegisterRequest.class.getRecordComponents())
                .extracting(RecordComponent::getName)
                .containsExactly("username", "password", "email");
    }

    @Test
    void registerRequest_validatesCanonicalUsernameLength() {
        RegisterRequest request = new RegisterRequest(
                "  ab  ",
                "password123",
                "ab@example.com"
        );

        assertThat(request.username()).isEqualTo("ab");
        assertThat(validator.validate(request))
                .anySatisfy(violation -> {
                    assertThat(violation.getPropertyPath().toString()).isEqualTo("username");
                    assertThat(violation.getMessage())
                            .isEqualTo("Username must be between 3 and 33 characters");
                });
    }

    @Test
    void loginAndProfileIdentityRequestsUseTheSameCanonicalForm() {
        LoginRequest login = new LoginRequest("  MixedCase  ", "password123");
        ChangeUsernameRequest username = new ChangeUsernameRequest("  NewName  ");
        ChangeEmailRequest email = new ChangeEmailRequest(
                "  New.Email@Example.COM  ",
                "password123"
        );

        assertThat(login.username()).isEqualTo("MixedCase");
        assertThat(username.newUsername()).isEqualTo("NewName");
        assertThat(email.newEmail()).isEqualTo("new.email@example.com");
    }

    @ParameterizedTest
    @ValueSource(strings = {"bad.name", "bad name", "naïve", "bad$name"})
    void usernameWrites_rejectCharactersOutsideTheAsciiPolicy(String invalidUsername) {
        RegisterRequest registration = new RegisterRequest(
                invalidUsername,
                "password123",
                "user@example.com"
        );
        ChangeUsernameRequest profileChange = new ChangeUsernameRequest(invalidUsername);

        assertThat(validator.validate(registration))
                .anySatisfy(violation -> {
                    assertThat(violation.getPropertyPath().toString()).isEqualTo("username");
                    assertThat(violation.getMessage()).contains("ASCII letters");
                });
        assertThat(validator.validate(profileChange))
                .anySatisfy(violation -> {
                    assertThat(violation.getPropertyPath().toString()).isEqualTo("newUsername");
                    assertThat(violation.getMessage()).contains("ASCII letters");
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "User_1-test", "ABC_123", "a-b"})
    void usernameWrites_acceptTheDocumentedAsciiPolicy(String validUsername) {
        RegisterRequest registration = new RegisterRequest(
                validUsername,
                "password123",
                "user@example.com"
        );
        ChangeUsernameRequest profileChange = new ChangeUsernameRequest(validUsername);

        assertThat(validator.validate(registration)).isEmpty();
        assertThat(validator.validate(profileChange)).isEmpty();
    }

    @Test
    void login_remainsCompatibleWithLegacyUsernameCharacters() {
        LoginRequest login = new LoginRequest("  naïve.user  ", "password123");

        assertThat(login.username()).isEqualTo("naïve.user");
        assertThat(validator.validate(login)).isEmpty();
    }

    @Test
    void passwordRejectsValuesThatExceedBcryptUtf8Limit() {
        RegisterRequest asciiTooLong = new RegisterRequest(
                "valid-user",
                "a".repeat(73),
                "valid@example.com"
        );
        RegisterRequest multibyteTooLong = new RegisterRequest(
                "valid-user",
                "\u00E9".repeat(37),
                "valid@example.com"
        );

        assertThat(validator.validate(asciiTooLong))
                .anySatisfy(violation ->
                        assertThat(violation.getPropertyPath().toString())
                                .isEqualTo("password")
                );
        assertThat(validator.validate(multibyteTooLong))
                .anySatisfy(violation -> {
                    assertThat(violation.getPropertyPath().toString())
                            .isEqualTo("password");
                    assertThat(violation.getMessage())
                            .isEqualTo("Password must be at most 72 UTF-8 bytes");
                });
    }
}
