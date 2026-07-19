package com.example.demo.root.dto.response;

import java.time.Instant;

public record RootResponse(
        Long id,
        String title,
        String description,
        int activityRating,
        String authorUsername,
        Instant createdAt,
        Instant updatedAt
) {
}
