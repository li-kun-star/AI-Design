package com.aidesign.gallery;

import com.aidesign.common.security.AuthenticatedPrincipal;
import com.aidesign.common.security.SecurityUtils;
import com.aidesign.gallery.GalleryService.GalleryCategory;
import com.aidesign.gallery.GalleryService.GalleryPageResponse;
import com.aidesign.gallery.GalleryService.GallerySort;
import com.aidesign.gallery.GalleryService.LikeToggleResponse;
import com.aidesign.gallery.GalleryService.WorkCommentDto;
import com.aidesign.work.dto.WorkDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/gallery/works")
public class GalleryController {

    private final GalleryService galleryService;

    public GalleryController(GalleryService galleryService) {
        this.galleryService = galleryService;
    }

    @GetMapping
    public GalleryPageResponse listWorks(
            @RequestParam(value = "category", defaultValue = "ALL") GalleryCategory category,
            @RequestParam(value = "sort", defaultValue = "LATEST") GallerySort sort,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        Long viewerUserId = SecurityUtils.getPrincipal()
                .filter(AuthenticatedPrincipal::isUser)
                .map(AuthenticatedPrincipal::id)
                .orElse(null);
        return galleryService.listApprovedWorks(category, sort, page, size, viewerUserId);
    }

    @GetMapping("/{id}")
    public WorkDto getWork(@PathVariable Long id) {
        Long viewerUserId = SecurityUtils.getPrincipal()
                .filter(AuthenticatedPrincipal::isUser)
                .map(AuthenticatedPrincipal::id)
                .orElse(null);
        return galleryService.getApprovedWork(id, viewerUserId);
    }

    @PostMapping("/{id}/like")
    public LikeToggleResponse toggleLike(@PathVariable Long id) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return galleryService.toggleLike(id, user.id());
    }

    @GetMapping("/{id}/comments")
    public List<WorkCommentDto> listComments(@PathVariable Long id) {
        return galleryService.listComments(id);
    }

    @PostMapping("/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkCommentDto addComment(
            @PathVariable Long id,
            @Valid @RequestBody CreateCommentRequest request) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return galleryService.addComment(id, user.id(), request.content());
    }

    public record CreateCommentRequest(
            @NotBlank(message = "Comment content is required")
            @Size(min = 1, max = 300, message = "Comment content must be 1-300 characters")
            String content
    ) {
    }
}
