package com.example.demo.user.dto.response;

import java.time.Instant;

public record CurrentUserResponse(
        Long id,
        String username,
        String email,
        boolean emailVerified,
        boolean containsProfilePicture,
        String profilePictureUrl,
        String countryCode,
        Long helpfulMarks,
        Long commentsCount,
        Instant createdAt
) {
}
