package com.scp.platform.templateversion;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * SecurityConfig's URL rule for PATCH .../status only checks that the caller is one of
 * EDITOR/APPROVER/ADMIN — it can't see the request body, so it can't tell REVIEW (an
 * EDITOR action: submitting your own draft) apart from APPROVE/REJECT/PUBLISH/ARCHIVE
 * (APPROVER actions). That distinction is enforced here, per action, instead.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/templates/{templateId}/versions")
@Tag(name = "TemplateVersion", description = "버전 이력 조회 및 상태 전이(REVIEW/APPROVE/REJECT/PUBLISH/ARCHIVE)")
public class TemplateVersionController {

    private final TemplateVersionService templateVersionService;

    @GetMapping
    public List<TemplateVersionResponse> listVersions(@PathVariable Long templateId) {
        return templateVersionService.listVersions(templateId).stream()
                .map(TemplateVersionResponse::of)
                .toList();
    }

    /**
     * Lets an approver see the rendered layout before deciding on APPROVE/REJECT — works at
     * any status (unlike POST /api/contracts/preview, which requires PUBLISHED) since this
     * is exactly what's needed before that point. See TemplateVersionService#previewRendering.
     */
    @GetMapping("/{versionId}/preview")
    public TemplateVersionPreviewResponse preview(
            @PathVariable Long templateId, @PathVariable Long versionId) {
        return new TemplateVersionPreviewResponse(templateVersionService.previewRendering(versionId));
    }

    @PatchMapping("/{versionId}/status")
    public ResponseEntity<TemplateVersionResponse> transition(
            @AuthenticationPrincipal Long userId,
            Authentication authentication,
            @PathVariable Long templateId,
            @PathVariable Long versionId,
            @Valid @RequestBody TemplateVersionTransitionRequest request) {

        TemplateVersion result = switch (request.action()) {
            case REVIEW -> {
                requireAnyRole(authentication, "EDITOR", "ADMIN");
                yield templateVersionService.requestReview(versionId, userId);
            }
            case APPROVE -> {
                requireAnyRole(authentication, "APPROVER", "ADMIN");
                yield templateVersionService.approve(versionId, userId);
            }
            case REJECT -> {
                requireAnyRole(authentication, "APPROVER", "ADMIN");
                yield templateVersionService.reject(versionId, userId, request.reason());
            }
            case PUBLISH -> {
                requireAnyRole(authentication, "APPROVER", "ADMIN");
                yield templateVersionService.publish(versionId);
            }
            case ARCHIVE -> {
                requireAnyRole(authentication, "APPROVER", "ADMIN");
                yield templateVersionService.archive(versionId);
            }
        };
        return ResponseEntity.ok(TemplateVersionResponse.of(result));
    }

    /**
     * validFrom/validTo are normally set at content-creation time (POST/PUT on
     * TemplateController) — this endpoint is how you correct them afterward, through
     * REVIEW/APPROVE/PUBLISH, without branching a new version (see
     * TemplateVersion#updateValidityPeriod). Open to EDITOR/APPROVER/ADMIN alike since
     * it's a data correction, not an approval decision.
     */
    @PatchMapping("/{versionId}/validity-period")
    public ResponseEntity<TemplateVersionResponse> updateValidityPeriod(
            Authentication authentication,
            @PathVariable Long templateId,
            @PathVariable Long versionId,
            @RequestBody ValidityPeriodUpdateRequest request) {
        requireAnyRole(authentication, "EDITOR", "APPROVER", "ADMIN");
        TemplateVersion result = templateVersionService.updateValidityPeriod(
                versionId, request.validFrom(), request.validTo());
        return ResponseEntity.ok(TemplateVersionResponse.of(result));
    }

    private void requireAnyRole(Authentication authentication, String... roles) {
        boolean allowed = Arrays.stream(roles)
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .anyMatch(authentication.getAuthorities()::contains);
        if (!allowed) {
            throw new AccessDeniedException("이 작업을 수행할 권한이 없습니다: " + String.join(", ", roles) + " 역할이 필요합니다.");
        }
    }
}
