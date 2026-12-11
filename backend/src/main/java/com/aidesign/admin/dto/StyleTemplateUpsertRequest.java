package com.aidesign.admin.dto;

import com.aidesign.style.StyleStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StyleTemplateUpsertRequest(
        @NotBlank(message = "name is required")
        @Size(max = 64, message = "Name must not exceed 64 characters")
        String name,

        @NotBlank(message = "coverImageUrl is required")
        @Size(max = 255, message = "Cover image URL must not exceed 255 characters")
        String coverImageUrl,

        @NotBlank(message = "stylePrompt is required")
        @Size(max = 500, message = "Style prompt must not exceed 500 characters")
        String stylePrompt,

        @NotNull(message = "sortOrder is required")
        Integer sortOrder,

        @NotNull(message = "status is required")
        StyleStatus status
) {
}
