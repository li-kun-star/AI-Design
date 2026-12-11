package com.aidesign.ai.dto;

import com.aidesign.work.TextCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record TextCreativeRequest(
        @NotNull(message = "Category is required")
        TextCategory category,

        @NotEmpty(message = "At least 1 keyword is required")
        @Size(min = 1, max = 5, message = "Keywords count must be between 1 and 5")
        List<@NotBlank(message = "Keyword must not be blank") @Size(min = 1, max = 20, message = "Each keyword must be 1-20 characters") String> keywords,

        @Size(max = 100, message = "Context note must not exceed 100 characters")
        String contextNote
) {
}
