package com.aidesign.work.dto;

import com.aidesign.work.ExportPreset;
import com.aidesign.work.FrameStyle;
import jakarta.validation.constraints.NotNull;

public record ExportWorkRequest(
        @NotNull(message = "Export preset is required")
        ExportPreset preset,
        FrameStyle frameStyle
) {
}
