package com.aidesign.style;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StyleTemplateRepository extends JpaRepository<StyleTemplate, Long> {

    List<StyleTemplate> findByStatusOrderBySortOrderAscIdAsc(StyleStatus status);

    List<StyleTemplate> findAllByOrderBySortOrderAscIdAsc();

    boolean existsByNameAndIdNot(String name, Long id);

    boolean existsByName(String name);
}
