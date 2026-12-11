package com.aidesign.gallery;

import com.aidesign.common.exception.DomainException;
import com.aidesign.style.StyleTemplate;
import com.aidesign.style.StyleTemplateRepository;
import com.aidesign.user.User;
import com.aidesign.user.UserRepository;
import com.aidesign.work.ReviewStatus;
import com.aidesign.work.Work;
import com.aidesign.work.WorkRepository;
import com.aidesign.work.WorkType;
import com.aidesign.work.dto.WorkDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class GalleryService {

    private final WorkRepository workRepository;
    private final WorkLikeRepository workLikeRepository;
    private final WorkCommentRepository workCommentRepository;
    private final UserRepository userRepository;
    private final StyleTemplateRepository styleTemplateRepository;

    public GalleryService(
            WorkRepository workRepository,
            WorkLikeRepository workLikeRepository,
            WorkCommentRepository workCommentRepository,
            UserRepository userRepository,
            StyleTemplateRepository styleTemplateRepository) {
        this.workRepository = workRepository;
        this.workLikeRepository = workLikeRepository;
        this.workCommentRepository = workCommentRepository;
        this.userRepository = userRepository;
        this.styleTemplateRepository = styleTemplateRepository;
    }

    @Transactional(readOnly = true)
    public GalleryPageResponse listApprovedWorks(
            GalleryCategory category,
            GallerySort sort,
            int page,
            int size,
            Long viewerUserId) {

        int safePage = Math.max(0, page);
        int safeSize = Math.min(50, Math.max(1, size));

        List<WorkType> types = switch (category) {
            case ALL -> List.of(WorkType.STYLE_IMAGE, WorkType.WHITEBOARD_IMAGE, WorkType.CREATIVE_TEXT);
            case IMAGE -> List.of(WorkType.STYLE_IMAGE, WorkType.WHITEBOARD_IMAGE);
            case TEXT -> List.of(WorkType.CREATIVE_TEXT);
        };

        Sort springSort = sort == GallerySort.MOST_LIKED
                ? Sort.by(Sort.Order.desc("likeCount"), Sort.Order.desc("publishedAt"), Sort.Order.desc("id"))
                : Sort.by(Sort.Order.desc("publishedAt"), Sort.Order.desc("id"));

        Page<Work> result = workRepository.findByReviewStatusAndWorkTypeIn(
                ReviewStatus.APPROVED, types, PageRequest.of(safePage, safeSize, springSort));

        List<Work> works = result.getContent();
        Set<Long> likedIds = (viewerUserId != null && !works.isEmpty())
                ? Set.copyOf(workLikeRepository.findLikedWorkIds(
                        viewerUserId, works.stream().map(Work::getId).toList()))
                : Set.of();

        Set<Long> userIds = works.stream().map(Work::getUserId).collect(Collectors.toSet());
        Set<Long> styleIds = works.stream()
                .map(Work::getStyleTemplateId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());

        Map<Long, String> nicknames = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getNickname));
        Map<Long, String> styleNames = styleTemplateRepository.findAllById(styleIds).stream()
                .collect(Collectors.toMap(StyleTemplate::getId, StyleTemplate::getName));

        List<WorkDto> items = works.stream()
                .map(w -> WorkDto.from(
                        w,
                        nicknames.getOrDefault(w.getUserId(), ""),
                        w.getStyleTemplateId() != null ? styleNames.get(w.getStyleTemplateId()) : null,
                        likedIds.contains(w.getId())))
                .toList();

        return new GalleryPageResponse(items, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public WorkDto getApprovedWork(Long workId, Long viewerUserId) {
        Work work = requireApprovedWork(workId);
        String nickname = userRepository.findById(work.getUserId()).map(User::getNickname).orElse("");
        String styleName = work.getStyleTemplateId() == null ? null
                : styleTemplateRepository.findById(work.getStyleTemplateId()).map(StyleTemplate::getName).orElse(null);
        boolean likedByMe = viewerUserId != null && workLikeRepository.existsByWorkIdAndUserId(workId, viewerUserId);
        return WorkDto.from(work, nickname, styleName, likedByMe);
    }

    @Transactional
    public LikeToggleResponse toggleLike(Long workId, Long userId) {
        requireApprovedWork(workId);
        int deleted = workLikeRepository.deleteByWorkIdAndUserId(workId, userId);
        boolean liked;
        if (deleted > 0) {
            workRepository.decrementLikeCount(workId);
            liked = false;
        } else {
            WorkLike like = new WorkLike();
            like.setWorkId(workId);
            like.setUserId(userId);
            workLikeRepository.save(like);
            workRepository.incrementLikeCount(workId);
            liked = true;
        }
        Work refreshed = workRepository.findById(workId)
                .orElseThrow(() -> DomainException.notFound("WORK_NOT_FOUND", "Work not found"));
        return new LikeToggleResponse(liked, refreshed.getLikeCount());
    }

    @Transactional(readOnly = true)
    public List<WorkCommentDto> listComments(Long workId) {
        requireApprovedWork(workId);
        List<WorkComment> comments = workCommentRepository.findByWorkIdOrderByCreatedAtAscIdAsc(workId);
        Set<Long> userIds = comments.stream().map(WorkComment::getUserId).collect(Collectors.toSet());
        Map<Long, String> nicknames = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getNickname));

        return comments.stream()
                .map(c -> new WorkCommentDto(
                        c.getId(),
                        c.getUserId(),
                        nicknames.getOrDefault(c.getUserId(), ""),
                        c.getContent(),
                        c.getCreatedAt()))
                .toList();
    }

    @Transactional
    public WorkCommentDto addComment(Long workId, Long userId, String rawContent) {
        requireApprovedWork(workId);
        String trimmed = rawContent == null ? "" : rawContent.trim();
        if (trimmed.isEmpty() || trimmed.length() > 300) {
            throw DomainException.badRequest("INVALID_COMMENT", "Comment must be 1-300 characters");
        }

        WorkComment comment = new WorkComment();
        comment.setWorkId(workId);
        comment.setUserId(userId);
        comment.setContent(trimmed);
        WorkComment saved = workCommentRepository.save(comment);
        workRepository.incrementCommentCount(workId);

        String nickname = userRepository.findById(userId).map(User::getNickname).orElse("");
        return new WorkCommentDto(saved.getId(), saved.getUserId(), nickname, saved.getContent(), saved.getCreatedAt());
    }

    private Work requireApprovedWork(Long workId) {
        Work work = workRepository.findById(workId)
                .orElseThrow(() -> DomainException.notFound("WORK_NOT_FOUND", "Work not found"));
        if (work.getReviewStatus() != ReviewStatus.APPROVED) {
            throw DomainException.notFound("WORK_NOT_PUBLISHED", "Work is not published in gallery");
        }
        return work;
    }

    public enum GalleryCategory {
        ALL, IMAGE, TEXT
    }

    public enum GallerySort {
        LATEST, MOST_LIKED
    }

    public record GalleryPageResponse(List<WorkDto> items, long totalElements) {
    }

    public record LikeToggleResponse(boolean liked, int likeCount) {
    }

    public record WorkCommentDto(Long id, Long userId, String authorNickname, String content, Instant createdAt) {
    }
}
