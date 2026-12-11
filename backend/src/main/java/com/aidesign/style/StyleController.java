package com.aidesign.style;

import com.aidesign.style.dto.StyleTemplateDto;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/styles")
public class StyleController {

    private final StyleTemplateRepository styleTemplateRepository;

    public StyleController(StyleTemplateRepository styleTemplateRepository) {
        this.styleTemplateRepository = styleTemplateRepository;
    }

    @GetMapping
    public List<StyleTemplateDto> listEnabledStyles() {
        return styleTemplateRepository.findByStatusOrderBySortOrderAscIdAsc(StyleStatus.ENABLED)
                .stream()
                .map(StyleTemplateDto::from)
                .toList();
    }
}
