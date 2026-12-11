package com.aidesign.ai;

import com.aidesign.ai.dto.DesignAdviceResponse;
import com.aidesign.ai.dto.StyleTransferResponse;
import com.aidesign.common.exception.DomainException;
import com.aidesign.common.storage.StorageService;
import com.aidesign.common.storage.StorageService.StoredImage;
import com.aidesign.style.StyleStatus;
import com.aidesign.style.StyleTemplate;
import com.aidesign.style.StyleTemplateRepository;
import com.aidesign.user.User;
import com.aidesign.user.UserCreditService;
import com.aidesign.user.UserRepository;
import com.aidesign.work.ReviewStatus;
import com.aidesign.work.Work;
import com.aidesign.work.WorkRepository;
import com.aidesign.work.WorkType;
import com.aidesign.work.dto.WorkDto;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Service
public class AiStudioService {

    public static final int STYLE_TRANSFER_COST = 2;
    public static final int DESIGN_ADVICE_COST = 1;

    private final StyleTemplateRepository styleTemplateRepository;
    private final WorkRepository workRepository;
    private final UserRepository userRepository;
    private final StorageService storageService;
    private final UserCreditService userCreditService;
    private final AiImageClient aiImageClient;
    private final AiTextClient aiTextClient;
    private final AiCallAuditService auditService;
    private final MeterRegistry meterRegistry;

    public AiStudioService(
            StyleTemplateRepository styleTemplateRepository,
            WorkRepository workRepository,
            UserRepository userRepository,
            StorageService storageService,
            UserCreditService userCreditService,
            AiImageClient aiImageClient,
            AiTextClient aiTextClient,
            AiCallAuditService auditService,
            MeterRegistry meterRegistry) {
        this.styleTemplateRepository = styleTemplateRepository;
        this.workRepository = workRepository;
        this.userRepository = userRepository;
        this.storageService = storageService;
        this.userCreditService = userCreditService;
        this.aiImageClient = aiImageClient;
        this.aiTextClient = aiTextClient;
        this.auditService = auditService;
        this.meterRegistry = meterRegistry;
    }

    public StyleTransferResponse applyStyleTransfer(
            Long userId,
            MultipartFile image,
            Long styleTemplateId,
            String title) {

        StoredImage source = storageService.storeUploadedImage(image, "sources");

        StyleTemplate style = styleTemplateRepository.findById(styleTemplateId)
                .orElseThrow(() -> DomainException.badRequest("STYLE_NOT_FOUND", "Style template does not exist"));
        if (style.getStatus() != StyleStatus.ENABLED) {
            throw DomainException.badRequest("STYLE_DISABLED", "Selected style template is disabled");
        }

        String resolvedTitle = (title != null && !title.isBlank())
                ? title.trim()
                : style.getName() + " 风格创作";
        if (resolvedTitle.length() > 100) {
            throw DomainException.badRequest("INVALID_TITLE", "Title must not exceed 100 characters");
        }

        userCreditService.deductCredits(userId, STYLE_TRANSFER_COST);
        long startNs = System.nanoTime();
        byte[] styledBytes;
        try {
            styledBytes = aiImageClient.applyStyleTransfer(source.bytes(), source.extension(), style.getStylePrompt());
        } catch (RuntimeException ex) {
            long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
            userCreditService.refundCredits(userId, STYLE_TRANSFER_COST);
            auditService.recordFailure(userId, AiCapability.STYLE_TRANSFER, durationMs, ex.getMessage());
            if (ex instanceof DomainException domainEx) {
                throw domainEx;
            }
            throw DomainException.badGateway("AI_IMAGE_SERVICE_ERROR", "Style transfer failed: " + ex.getMessage());
        }

        long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
        String resultUrl = storageService.storeBytes(styledBytes, "styles", "png");

        Work work = new Work();
        work.setUserId(userId);
        work.setWorkType(WorkType.STYLE_IMAGE);
        work.setTitle(resolvedTitle);
        work.setImageUrl(resultUrl);
        work.setSourceImageUrl(source.url());
        work.setStyleTemplateId(style.getId());
        work.setReviewStatus(ReviewStatus.PRIVATE);
        Work saved = workRepository.save(work);

        auditService.recordSuccess(userId, AiCapability.STYLE_TRANSFER, durationMs, STYLE_TRANSFER_COST);
        meterRegistry.counter("ai_design_works_created_total", "work_type", WorkType.STYLE_IMAGE.name()).increment();

        int remainingCredits = userCreditService.getRemainingCredits(userId);
        String authorNickname = userRepository.findById(userId).map(User::getNickname).orElse("");
        return new StyleTransferResponse(
                WorkDto.from(saved, authorNickname, style.getName(), false),
                remainingCredits
        );
    }

    public DesignAdviceResponse generateDesignAdvice(Long userId, Long workId, MultipartFile image) {
        byte[] imageBytes;
        String extension;

        if (image != null && !image.isEmpty()) {
            StoredImage stored = storageService.storeUploadedImage(image, "advice");
            imageBytes = stored.bytes();
            extension = stored.extension();
        } else if (workId != null) {
            Work work = workRepository.findById(workId)
                    .orElseThrow(() -> DomainException.notFound("WORK_NOT_FOUND", "Work not found"));
            if (!work.getUserId().equals(userId) && work.getReviewStatus() != ReviewStatus.APPROVED) {
                throw DomainException.forbidden("FORBIDDEN", "Cannot access private work of another user");
            }
            if (work.getImageUrl() == null || work.getImageUrl().isBlank()) {
                throw DomainException.badRequest("WORK_NOT_IMAGE", "Design advice requires an image work");
            }
            Path path = storageService.resolveStoredPathFromUrl(work.getImageUrl());
            try {
                imageBytes = Files.readAllBytes(path);
            } catch (IOException ex) {
                throw DomainException.notFound("FILE_NOT_FOUND", "Work image file could not be read");
            }
            String url = work.getImageUrl();
            int dot = url.lastIndexOf('.');
            extension = dot >= 0 ? url.substring(dot + 1) : "png";
        } else {
            throw DomainException.badRequest("MISSING_IMAGE_OR_WORK", "Either workId or image must be provided");
        }

        userCreditService.deductCredits(userId, DESIGN_ADVICE_COST);
        long startNs = System.nanoTime();
        AiTextClient.DesignAdvicePayload advice;
        try {
            advice = aiTextClient.generateDesignAdvice(imageBytes, extension);
        } catch (RuntimeException ex) {
            long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
            userCreditService.refundCredits(userId, DESIGN_ADVICE_COST);
            auditService.recordFailure(userId, AiCapability.DESIGN_ADVICE, durationMs, ex.getMessage());
            if (ex instanceof DomainException domainEx) {
                throw domainEx;
            }
            throw DomainException.badGateway("AI_TEXT_SERVICE_ERROR", "Design advice failed: " + ex.getMessage());
        }

        long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
        auditService.recordSuccess(userId, AiCapability.DESIGN_ADVICE, durationMs, DESIGN_ADVICE_COST);
        int remainingCredits = userCreditService.getRemainingCredits(userId);
        return new DesignAdviceResponse(advice.colors(), advice.compositionTips(), remainingCredits);
    }
}
