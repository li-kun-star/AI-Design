package com.aidesign.workspace.dto;

public record ToolStepDto(
        int stepIndex,
        String toolName,
        String status,
        String summary,
        int durationMs,
        Integer artifactVersion
) {
}
