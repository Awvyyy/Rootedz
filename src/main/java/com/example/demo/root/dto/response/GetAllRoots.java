package com.example.demo.root.dto.response;

import java.util.List;

public record GetAllRoots(
        List<RootResponse> roots,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext
) {
}
