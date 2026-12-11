package com.aidesign.ai;

import com.aidesign.ai.dto.TextCreativeRequest;
import com.aidesign.ai.dto.TextCreativeResponse;
import com.aidesign.common.exception.DomainException;
import com.aidesign.user.UserCreditService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AiTextCreativeService {

    public static final int TEXT_CREATIVE_COST = 1;

    private final UserCreditService userCreditService;
    private final AiTextClient aiTextClient;
    private final AiCallAuditService auditService;

    public AiTextCreativeService(
            UserCreditService userCreditService,
            AiTextClient aiTextClient,
            AiCallAuditService auditService) {
        this.userCreditService = userCreditService;
        this.aiTextClient = aiTextClient;
        this.auditService = auditService;
    }

    public TextCreativeResponse generate(Long userId, TextCreativeRequest request) {
        List<String> cleanedKeywords = request.keywords().stream()
                .map(String::trim)
                .filter(k -> !k.isEmpty())
                .toList();
        if (cleanedKeywords.isEmpty() || cleanedKeywords.size() > 5) {
            throw DomainException.badRequest("INVALID_KEYWORDS", "Between 1 and 5 non-empty keywords are required");
        }

        userCreditService.deductCredits(userId, TEXT_CREATIVE_COST);
        long startNs = System.nanoTime();
        String textContent;
        try {
            textContent = aiTextClient.generateCreativeText(
                    request.category(),
                    cleanedKeywords,
                    request.contextNote()
            );
        } catch (RuntimeException ex) {
            long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
            userCreditService.refundCredits(userId, TEXT_CREATIVE_COST);
            auditService.recordFailure(userId, AiCapability.TEXT_CREATIVE, durationMs, ex.getMessage());
            if (ex instanceof DomainException domainEx) {
                throw domainEx;
            }
            throw DomainException.badGateway("AI_TEXT_SERVICE_ERROR", "Text creative generation failed: " + ex.getMessage());
        }

        long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
        auditService.recordSuccess(userId, AiCapability.TEXT_CREATIVE, durationMs, TEXT_CREATIVE_COST);
        int remaining = userCreditService.getRemainingCredits(userId);
        return new TextCreativeResponse(textContent, remaining);
    }
}
