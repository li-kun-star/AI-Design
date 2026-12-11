package com.aidesign.work.dto;

import com.aidesign.work.TextCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record TextCreativeSaveRequest(
        @NotBlank(message = "Title is required")
        @Size(min = 1, max = 100, message = "Title must be 1-100 characters")
        String title,

        @NotNull(message = "Category is required")
        TextCategory category,

        @NotEmpty(message = "At least 1 keyword is required")
        @Size(min = 1, max = 5, message = "Keywords count must be between 1 and 5")
        List<@NotBlank(message = "Keyword must not be blank") @Size(min = 1, max = 20, message = "Each keyword must be 1-20 characters") String> keywords,

        @NotBlank(message = "Text content is required")
        @Size(min = 1, max = 5000, message = "Text content must be 1-5000 characters")
        String textContent
) {
}
