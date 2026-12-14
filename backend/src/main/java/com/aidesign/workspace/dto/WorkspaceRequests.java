package com.aidesign.workspace.dto;

import com.aidesign.workspace.SessionPreset;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class WorkspaceRequests {

    private WorkspaceRequests() {
    }

    public record CreateSessionRequest(
            @Size(min = 1, max = 100, message = "Title must be 1-100 characters")
            String title,
            SessionPreset preset
    ) {
    }

    public record UpdateSessionRequest(
            @Size(min = 1, max = 100, message = "Title must be 1-100 characters")
            String title,
            SessionPreset preset
    ) {
    }

    public record EnableCollabRequest(
            @Min(value = 2, message = "maxParticipants must be between 2 and 6")
            @Max(value = 6, message = "maxParticipants must be between 2 and 6")
            Integer maxParticipants
    ) {
    }

    public record UpdateTextArtifactRequest(
            @Size(min = 1, max = 100, message = "Title must be 1-100 characters")
            String title,
            @NotBlank(message = "Text content is required")
            @Size(min = 1, max = 5000, message = "Text content must be 1-5000 characters")
            String textContent
    ) {
    }

    public record SaveArtifactToWorkRequest(
            @NotBlank(message = "Title is required")
            @Size(min = 1, max = 100, message = "Title must be 1-100 characters")
            String title,
            @Size(max = 5000, message = "Text content must not exceed 5000 characters")
            String textContent
    ) {
    }
}
