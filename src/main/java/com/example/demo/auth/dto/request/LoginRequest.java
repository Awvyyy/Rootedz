package com.example.demo.auth.dto.request;

import com.example.demo.user.UserIdentityNormalizer;
import com.example.demo.validation.Utf8ByteLength;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "Username is required")
        @Size(min = 3, max = 33, message = "Username must be between 3 and 33 characters")
        String username,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
        @Utf8ByteLength(max = 72, message = "Password must be at most 72 UTF-8 bytes")
        String password
) implements AuthRequest {
    public LoginRequest {
        username = UserIdentityNormalizer.canonicalUsername(username);
    }
}
