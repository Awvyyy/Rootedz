package com.example.demo.user.dto.request;

import com.example.demo.validation.Utf8ByteLength;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @NotBlank(message = "Old password is required")
        @Size(min = 8, max = 72, message = "Old password must be between 8 and 72 characters")
        @Utf8ByteLength(max = 72, message = "Old password must be at most 72 UTF-8 bytes")
        String oldPassword,

        @NotBlank(message = "New password is required")
        @Size(min = 8, max = 72, message = "New password must be between 8 and 72 characters")
        @Utf8ByteLength(max = 72, message = "New password must be at most 72 UTF-8 bytes")
        String newPassword
) {
}
