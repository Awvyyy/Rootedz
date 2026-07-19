package com.example.demo.user.dto.request;

import com.example.demo.user.UserIdentityNormalizer;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ChangeUsernameRequest(
        @NotBlank(message = "Username is required")
        @Size(min = 3, max = 33, message = "Username must be between 3 and 33 characters")
        @Pattern(
                regexp = UserIdentityNormalizer.USERNAME_WRITE_PATTERN,
                message = UserIdentityNormalizer.USERNAME_WRITE_MESSAGE
        )
        String newUsername
) {
    public ChangeUsernameRequest {
        newUsername = UserIdentityNormalizer.canonicalUsername(newUsername);
    }
}
