package com.scp.platform.variable;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Grouped under the "Template" tag (not a 5th tag) since it's nested under
// /api/templates/{id}/variables and conceptually part of template authoring.
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/templates/{templateId}/variables")
@Tag(name = "Template", description = "템플릿 생성/조회/수정, PUBLISHED 목록 조회")
public class VariableController {

    private final VariableService variableService;

    @PostMapping
    public ResponseEntity<VariableResponse> register(
            @PathVariable Long templateId, @Valid @RequestBody VariableRegisterRequest request) {
        Variable variable = variableService.register(
                templateId, request.name(), request.type(), request.defaultValue());
        return ResponseEntity.status(HttpStatus.CREATED).body(VariableResponse.of(variable));
    }
}
