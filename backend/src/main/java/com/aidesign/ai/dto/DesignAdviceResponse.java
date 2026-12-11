package com.aidesign.ai.dto;

import java.util.List;

public record DesignAdviceResponse(
        List<ColorSuggestion> colors,
        List<String> compositionTips,
        Integer remainingCredits
) {
    public record ColorSuggestion(
            String hex,
            String role,
            String usage
    ) {
    }
}
