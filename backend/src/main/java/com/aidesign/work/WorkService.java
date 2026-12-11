package com.aidesign.work;

import com.aidesign.common.exception.DomainException;
import com.aidesign.style.StyleTemplate;
import com.aidesign.style.StyleTemplateRepository;
import com.aidesign.user.User;
import com.aidesign.user.UserRepository;
import com.aidesign.work.dto.ExportWorkRequest;
import com.aidesign.work.dto.TextCreativeSaveRequest;
import com.aidesign.work.dto.WorkDto;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class WorkService {

    private final WorkRepository workRepository;
    private final UserRepository userRepository;
    private final StyleTemplateRepository styleTemplateRepository;
    private final WorkExportService workExportService;
    private final MeterRegistry meterRegistry;

    public WorkService(
            WorkRepository workRepository,
            UserRepository userRepository,
            StyleTemplateRepository styleTemplateRepository,
            WorkExportService workExportService,
            MeterRegistry meterRegistry) {
        this.workRepository = workRepository;
        this.userRepository = userRepository;
        this.styleTemplateRepository = styleTemplateRepository;
        this.workExportService = workExportService;
        this.meterRegistry = meterRegistry;
    }

    @Transactional
    public WorkDto saveTextWork(Long userId, TextCreativeSaveRequest request) {
        String joinedKeywords = request.keywords().stream()
                .map(String::trim)
                .filter(k -> !k.isEmpty())
                .collect(Collectors.joining(","));
        if (joinedKeywords.isEmpty() || joinedKeywords.length() > 100) {
            throw DomainException.badRequest("INVALID_KEYWORDS", "Keywords must join to 1-100 characters");
        }

        Work work = new Work();
        work.setUserId(userId);
        work.setWorkType(WorkType.CREATIVE_TEXT);
        work.setTitle(request.title().trim());
        work.setTextCategory(request.category());
        work.setKeywords(joinedKeywords);
        work.setTextContent(request.textContent().trim());
        work.setReviewStatus(ReviewStatus.PRIVATE);
        Work saved = workRepository.save(work);

        meterRegistry.counter("ai_design_works_created_total", "work_type", WorkType.CREATIVE_TEXT.name()).increment();
        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<WorkDto> listMyWorks(Long userId, WorkType workType) {
        List<Work> works = workType == null
                ? workRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId)
                : workRepository.findByUserIdAndWorkTypeOrderByCreatedAtDescIdDesc(userId, workType);
        return toDtos(works);
    }

    @Transactional(readOnly = true)
    public byte[] exportWork(Long userId, Long workId, ExportWorkRequest request) {
        Work work = workRepository.findById(workId)
                .orElseThrow(() -> DomainException.notFound("WORK_NOT_FOUND", "Work not found"));
        if (!work.getUserId().equals(userId) && work.getReviewStatus() != ReviewStatus.APPROVED) {
            throw DomainException.forbidden("FORBIDDEN", "Cannot export private work of another user");
        }
        return workExportService.exportWorkImage(work, request.preset(), request.frameStyle());
    }

    @Transactional
    public WorkDto submitForReview(Long userId, Long workId) {
        Work work = workRepository.findById(workId)
                .orElseThrow(() -> DomainException.notFound("WORK_NOT_FOUND", "Work not found"));
        if (!work.getUserId().equals(userId)) {
            throw DomainException.forbidden("FORBIDDEN", "Only the work owner can submit it for review");
        }
        if (work.getReviewStatus() != ReviewStatus.PRIVATE && work.getReviewStatus() != ReviewStatus.REJECTED) {
            throw DomainException.badRequest("INVALID_REVIEW_TRANSITION",
                    "Work in status " + work.getReviewStatus() + " cannot be submitted for review");
        }
        work.setReviewStatus(ReviewStatus.PENDING);
        work.setRejectReason(null);
        Work saved = workRepository.save(work);
        return toDto(saved);
    }

    public WorkDto toDto(Work work) {
        String nickname = userRepository.findById(work.getUserId()).map(User::getNickname).orElse("");
        String styleName = work.getStyleTemplateId() == null ? null
                : styleTemplateRepository.findById(work.getStyleTemplateId()).map(StyleTemplate::getName).orElse(null);
        return WorkDto.from(work, nickname, styleName, false);
    }

    public List<WorkDto> toDtos(List<Work> works) {
        Set<Long> userIds = works.stream().map(Work::getUserId).collect(Collectors.toSet());
        Set<Long> styleIds = works.stream()
                .map(Work::getStyleTemplateId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());

        Map<Long, String> nicknames = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getNickname));
        Map<Long, String> styleNames = styleTemplateRepository.findAllById(styleIds).stream()
                .collect(Collectors.toMap(StyleTemplate::getId, StyleTemplate::getName));

        return works.stream()
                .map(w -> WorkDto.from(
                        w,
                        nicknames.getOrDefault(w.getUserId(), ""),
                        w.getStyleTemplateId() != null ? styleNames.get(w.getStyleTemplateId()) : null,
                        false))
                .toList();
    }
}
