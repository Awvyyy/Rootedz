package com.example.demo.auth.dto.request;

import com.example.demo.user.UserIdentityNormalizer;
import com.example.demo.validation.Utf8ByteLength;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Username is required")
        @Size(min = 3, max = 33, message = "Username must be between 3 and 33 characters")
        @Pattern(
                regexp = UserIdentityNormalizer.USERNAME_WRITE_PATTERN,
                message = UserIdentityNormalizer.USERNAME_WRITE_MESSAGE
        )
        String username,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
        @Utf8ByteLength(max = 72, message = "Password must be at most 72 UTF-8 bytes")
        String password,

        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        String email
) implements AuthRequest {
    public RegisterRequest {
        username = UserIdentityNormalizer.canonicalUsername(username);
        email = UserIdentityNormalizer.canonicalEmail(email);
    }
}
