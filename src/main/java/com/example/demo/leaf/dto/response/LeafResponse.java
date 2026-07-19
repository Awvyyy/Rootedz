package com.example.demo.leaf.dto.response;

import java.time.Instant;

public record LeafResponse(
        Long id,
        Long branchId,
        String authorName,
        String branchName,
        String commentary,
        Integer rating,
        boolean likedByCurrentUser,
        Instant createdAt,
        Instant updatedAt
) {
}
