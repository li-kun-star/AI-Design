package com.aidesign.admin.dto;

import com.aidesign.user.AccountStatus;
import jakarta.validation.constraints.NotNull;

public record UserStatusUpdateRequest(
        @NotNull(message = "status is required")
        AccountStatus status
) {
}
