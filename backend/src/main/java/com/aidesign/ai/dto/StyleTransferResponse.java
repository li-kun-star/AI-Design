package com.aidesign.ai.dto;

import com.aidesign.work.dto.WorkDto;

public record StyleTransferResponse(
        WorkDto work,
        Integer remainingCredits
) {
}
