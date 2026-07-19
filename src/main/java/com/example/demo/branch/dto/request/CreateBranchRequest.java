package com.example.demo.branch.dto.request;

import com.example.demo.validation.PathTitlePolicy;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateBranchRequest(
        @NotBlank(message = "Title is required")
        @Size(max = 255, message = "Title must be at most 255 characters")
        @Pattern(
                regexp = PathTitlePolicy.SAFE_TITLE_PATTERN,
                message = PathTitlePolicy.SAFE_TITLE_MESSAGE
        )
        String title,

        @NotBlank(message = "Description is required")
        @Size(max = 10_000, message = "Description must be at most 10000 characters")
        String description,

        @NotBlank(message = "Root title is required")
        @Size(max = 255, message = "Root title must be at most 255 characters")
        @Pattern(
                regexp = PathTitlePolicy.SAFE_TITLE_PATTERN,
                message = PathTitlePolicy.SAFE_TITLE_MESSAGE
        )
        String rootTitle,

        @Size(max = 255, message = "Tags must be at most 255 characters")
        String tags,

        @Size(max = 2_000, message = "Photo URL must be at most 2000 characters")
        String photoOriginalUrl
) {
    public CreateBranchRequest {
        title = PathTitlePolicy.normalize(title);
        description = description == null ? null : description.strip();
        rootTitle = PathTitlePolicy.normalize(rootTitle);
        tags = tags == null ? null : tags.strip();
        photoOriginalUrl = photoOriginalUrl == null ? null : photoOriginalUrl.strip();
    }
}
