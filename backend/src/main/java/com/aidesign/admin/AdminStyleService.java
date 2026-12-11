package com.aidesign.admin;

import com.aidesign.admin.dto.StyleTemplateUpsertRequest;
import com.aidesign.common.exception.DomainException;
import com.aidesign.style.StyleTemplate;
import com.aidesign.style.StyleTemplateRepository;
import com.aidesign.style.dto.StyleTemplateDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AdminStyleService {

    private final StyleTemplateRepository styleTemplateRepository;

    public AdminStyleService(StyleTemplateRepository styleTemplateRepository) {
        this.styleTemplateRepository = styleTemplateRepository;
    }

    @Transactional(readOnly = true)
    public List<StyleTemplateDto> listAll() {
        return styleTemplateRepository.findAllByOrderBySortOrderAscIdAsc().stream()
                .map(StyleTemplateDto::from)
                .toList();
    }

    @Transactional
    public StyleTemplateDto create(StyleTemplateUpsertRequest request) {
        String name = request.name().trim();
        if (styleTemplateRepository.existsByName(name)) {
            throw DomainException.conflict("STYLE_NAME_EXISTS", "Style template name already exists");
        }
        StyleTemplate template = new StyleTemplate();
        apply(template, name, request);
        return StyleTemplateDto.from(styleTemplateRepository.save(template));
    }

    @Transactional
    public StyleTemplateDto update(Long id, StyleTemplateUpsertRequest request) {
        StyleTemplate template = styleTemplateRepository.findById(id)
                .orElseThrow(() -> DomainException.notFound("STYLE_NOT_FOUND", "Style template not found"));
        String name = request.name().trim();
        if (styleTemplateRepository.existsByNameAndIdNot(name, id)) {
            throw DomainException.conflict("STYLE_NAME_EXISTS", "Style template name already exists");
        }
        apply(template, name, request);
        return StyleTemplateDto.from(styleTemplateRepository.save(template));
    }

    private void apply(StyleTemplate template, String name, StyleTemplateUpsertRequest request) {
        template.setName(name);
        template.setCoverImageUrl(request.coverImageUrl().trim());
        template.setStylePrompt(request.stylePrompt().trim());
        template.setSortOrder(request.sortOrder());
        template.setStatus(request.status());
    }
}
