package com.example.demo.leaf.dto.response;

import java.util.List;

public record GetAllLeaves(
        List<LeafResponse> leaves,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext
) {
}
