package com.scp.platform.template;

import com.scp.platform.templateversion.TemplateVersion;
import com.scp.platform.templateversion.TemplateVersionResponse;
import com.scp.platform.templateversion.TemplateVersionService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/templates")
@Tag(name = "Template", description = "템플릿 생성/조회/수정, PUBLISHED 목록 조회")
public class TemplateController {

    private final TemplateService templateService;
    private final TemplateVersionService templateVersionService;

    @PostMapping
    public ResponseEntity<TemplateVersionResponse> createTemplate(
            @AuthenticationPrincipal Long userId, @Valid @RequestBody TemplateCreateRequest request) {
        TemplateVersion initialVersion = templateService.createTemplate(
                request.title(), request.html(), userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(TemplateVersionResponse.of(initialVersion));
    }

    @GetMapping
    public List<TemplateSummary> listTemplates() {
        return templateService.listTemplates();
    }

    @GetMapping("/{id}")
    public Template getTemplate(@PathVariable Long id) {
        return templateService.getTemplate(id);
    }

    /** Backed by TemplateVersionService's Redis-cached lookup (see PLANNING.md 3.2 성능). */
    @GetMapping("/published")
    public List<TemplateVersionResponse> listPublished() {
        return templateVersionService.listAllPublished().stream()
                .map(TemplateVersionResponse::of)
                .toList();
    }

    @PutMapping("/{id}")
    public ResponseEntity<TemplateVersionResponse> editTemplate(
            @AuthenticationPrincipal Long userId, @PathVariable Long id, @Valid @RequestBody TemplateEditRequest request) {
        TemplateVersion newDraft = templateService.editTemplate(id, request.html(), userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(TemplateVersionResponse.of(newDraft));
    }
}
