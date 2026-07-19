package com.example.demo.root.dto.request;

import com.example.demo.validation.PathTitlePolicy;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateRootRequest(
        @NotBlank(message = "Title is required")
        @Size(max = 255, message = "Title must be at most 255 characters")
        @Pattern(
                regexp = PathTitlePolicy.SAFE_TITLE_PATTERN,
                message = PathTitlePolicy.SAFE_TITLE_MESSAGE
        )
        String title,

        @NotBlank(message = "Description is required")
        @Size(max = 10_000, message = "Description must be at most 10000 characters")
        String description
) {
    public CreateRootRequest {
        title = PathTitlePolicy.normalize(title);
        description = description == null ? null : description.strip();
    }
}
