package com.aidesign.work;

import com.aidesign.common.security.AuthenticatedPrincipal;
import com.aidesign.common.security.SecurityUtils;
import com.aidesign.work.dto.ExportWorkRequest;
import com.aidesign.work.dto.TextCreativeSaveRequest;
import com.aidesign.work.dto.WorkDto;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
@RequestMapping("/api/works")
public class WorkController {

    private final WorkService workService;

    public WorkController(WorkService workService) {
        this.workService = workService;
    }

    @PostMapping("/text")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkDto saveTextWork(@Valid @RequestBody TextCreativeSaveRequest request) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return workService.saveTextWork(user.id(), request);
    }

    @GetMapping("/mine")
    public List<WorkDto> listMyWorks(@RequestParam(value = "workType", required = false) WorkType workType) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return workService.listMyWorks(user.id(), workType);
    }

    @PostMapping(value = "/{id}/export", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> exportWork(
            @PathVariable Long id,
            @Valid @RequestBody ExportWorkRequest request) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        byte[] png = workService.exportWork(user.id(), id, request);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"work-" + id + "-" + request.preset().name().toLowerCase() + ".png\"")
                .body(png);
    }

    @PostMapping("/{id}/publish")
    public WorkDto publishWork(@PathVariable Long id) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return workService.submitForReview(user.id(), id);
    }
}
