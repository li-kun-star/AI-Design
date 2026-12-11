package com.aidesign.ai.dto;

public record TextCreativeResponse(
        String textContent,
        Integer remainingCredits
) {
}
