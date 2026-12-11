package com.aidesign.admin.dto;

import com.aidesign.work.ReviewStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record WorkReviewRequest(
        @NotNull(message = "decision is required")
        ReviewStatus decision,

        @Size(min = 1, max = 200, message = "Reject reason must be 1-200 characters")
        String rejectReason
) {
}
