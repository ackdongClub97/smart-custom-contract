package com.scp.platform.variable;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/templates/{templateId}/variables")
public class VariableController {

    private final VariableService variableService;

    @PostMapping
    public ResponseEntity<Variable> register(
            @PathVariable Long templateId, @Valid @RequestBody VariableRegisterRequest request) {
        Variable variable = variableService.register(
                templateId, request.name(), request.type(), request.defaultValue());
        return ResponseEntity.status(HttpStatus.CREATED).body(variable);
    }
}
