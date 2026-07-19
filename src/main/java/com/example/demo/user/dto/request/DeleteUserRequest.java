package com.example.demo.user.dto.request;

import com.example.demo.validation.Utf8ByteLength;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DeleteUserRequest(
        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
        @Utf8ByteLength(max = 72, message = "Password must be at most 72 UTF-8 bytes")
        String password
) {
}
