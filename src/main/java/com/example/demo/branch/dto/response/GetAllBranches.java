package com.example.demo.branch.dto.response;

import java.util.List;

public record GetAllBranches(
        List<BranchResponse> branches,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext
) {
}
