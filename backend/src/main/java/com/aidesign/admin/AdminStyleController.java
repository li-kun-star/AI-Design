package com.aidesign.admin;

import com.aidesign.admin.dto.StyleTemplateUpsertRequest;
import com.aidesign.style.dto.StyleTemplateDto;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/styles")
public class AdminStyleController {

    private final AdminStyleService adminStyleService;

    public AdminStyleController(AdminStyleService adminStyleService) {
        this.adminStyleService = adminStyleService;
    }

    @GetMapping
    public List<StyleTemplateDto> listStyles() {
        return adminStyleService.listAll();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StyleTemplateDto createStyle(@Valid @RequestBody StyleTemplateUpsertRequest request) {
        return adminStyleService.create(request);
    }

    @PutMapping("/{id}")
    public StyleTemplateDto updateStyle(
            @PathVariable Long id,
            @Valid @RequestBody StyleTemplateUpsertRequest request) {
        return adminStyleService.update(id, request);
    }
}
