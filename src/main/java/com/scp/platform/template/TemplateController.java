package com.scp.platform.template;

import com.scp.platform.common.exception.InvalidRequestException;
import com.scp.platform.docx.WordToHtmlConverter;
import com.scp.platform.templateversion.TemplateVersion;
import com.scp.platform.templateversion.TemplateVersionResponse;
import com.scp.platform.templateversion.TemplateVersionService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Content comes from exactly one of html (typed text) or file (an uploaded .docx,
 * converted via WordToHtmlConverter) — never both, never neither. Both create and edit
 * accept multipart/form-data uniformly so this choice is available at either point
 * (PLANNING.md 3.1 "템플릿 설계").
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/templates")
@Tag(name = "Template", description = "템플릿 생성/조회/수정, PUBLISHED 목록 조회")
@Validated
public class TemplateController {

    private final TemplateService templateService;
    private final TemplateVersionService templateVersionService;
    private final WordToHtmlConverter wordToHtmlConverter;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<TemplateVersionResponse> createTemplate(
            @AuthenticationPrincipal Long userId,
            @RequestParam @NotBlank String title,
            @RequestParam @NotBlank String category,
            @RequestParam(required = false) String html,
            @RequestParam(required = false) MultipartFile file,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyyMMdd") LocalDate validFrom,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyyMMdd") LocalDate validTo) {
        String resolvedHtml = resolveHtml(html, file);
        TemplateVersion initialVersion = templateService.createTemplate(
                title, category, resolvedHtml, userId, validFrom, validTo);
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

    @PutMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<TemplateVersionResponse> editTemplate(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long id,
            @RequestParam(required = false) String html,
            @RequestParam(required = false) MultipartFile file,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyyMMdd") LocalDate validFrom,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyyMMdd") LocalDate validTo) {
        String resolvedHtml = resolveHtml(html, file);
        TemplateVersion newDraft = templateService.editTemplate(id, resolvedHtml, userId, validFrom, validTo);
        return ResponseEntity.status(HttpStatus.CREATED).body(TemplateVersionResponse.of(newDraft));
    }

    private String resolveHtml(String html, MultipartFile file) {
        boolean hasHtml = html != null && !html.isBlank();
        boolean hasFile = file != null && !file.isEmpty();
        if (hasHtml && hasFile) {
            throw new InvalidRequestException("html과 file을 동시에 입력할 수 없습니다. 둘 중 하나만 입력하세요.");
        }
        if (!hasHtml && !hasFile) {
            throw new InvalidRequestException("html 또는 file 중 하나를 반드시 입력해야 합니다.");
        }
        return hasFile ? wordToHtmlConverter.convert(file) : html;
    }
}
