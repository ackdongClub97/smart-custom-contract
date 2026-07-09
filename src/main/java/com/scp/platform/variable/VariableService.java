package com.scp.platform.variable;

import com.scp.platform.templateversion.TemplateVersion;
import com.scp.platform.templateversion.TemplateVersionService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class VariableService {

    private final VariableRepository variableRepository;
    private final TemplateVersionService templateVersionService;

    /** Registers against the latest version of the template (must still be DRAFT). */
    @Transactional
    public Variable register(Long templateId, String name, VariableType type, String defaultValue) {
        TemplateVersion latest = templateVersionService.listVersions(templateId).get(0);
        Variable variable = new Variable(name, type, defaultValue, latest);
        return variableRepository.save(variable);
    }

    public List<Variable> listVariables(Long templateVersionId) {
        return variableRepository.findByTemplateVersionId(templateVersionId);
    }
}
