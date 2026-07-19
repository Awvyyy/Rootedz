package com.example.demo.branch.dto.response;

import java.time.Instant;

public record BranchResponse(
        Long id,
        Long rootId,
        String rootTitle,
        String title,
        String description,
        Integer commentsCount,
        Integer rating,
        String tags,
        boolean containsPhoto,
        String photoUrl,
        String authorName,
        boolean likedByCurrentUser,
        Instant createdAt,
        Instant updatedAt
) {
}
