package com.aidesign.ai;

import com.aidesign.ai.dto.DesignAdviceResponse;
import com.aidesign.ai.dto.StyleTransferResponse;
import com.aidesign.ai.dto.TextCreativeRequest;
import com.aidesign.ai.dto.TextCreativeResponse;
import com.aidesign.common.security.AuthenticatedPrincipal;
import com.aidesign.common.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final AiStudioService aiStudioService;
    private final AiTextCreativeService aiTextCreativeService;

    public AiController(AiStudioService aiStudioService, AiTextCreativeService aiTextCreativeService) {
        this.aiStudioService = aiStudioService;
        this.aiTextCreativeService = aiTextCreativeService;
    }

    @PostMapping(value = "/style-transfer", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public StyleTransferResponse styleTransfer(
            @RequestPart("image") MultipartFile image,
            @RequestParam("styleTemplateId") Long styleTemplateId,
            @RequestParam(value = "title", required = false) String title) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return aiStudioService.applyStyleTransfer(user.id(), image, styleTemplateId, title);
    }

    @PostMapping(value = "/design-advice", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public DesignAdviceResponse designAdvice(
            @RequestParam(value = "workId", required = false) Long workId,
            @RequestPart(value = "image", required = false) MultipartFile image) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return aiStudioService.generateDesignAdvice(user.id(), workId, image);
    }

    @PostMapping("/text-creative")
    public TextCreativeResponse textCreative(@Valid @RequestBody TextCreativeRequest request) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return aiTextCreativeService.generate(user.id(), request);
    }
}
