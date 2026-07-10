package com.scp.platform.variable;

/**
 * templateVersion flattened to templateVersionId — same reason as TemplateVersionResponse/
 * ContractResponse: Variable.templateVersion is @ManyToOne(fetch = LAZY), and that
 * TemplateVersion's own .template is too, so returning the Variable entity directly risks
 * Jackson hitting an uninitialized proxy two associations deep once the session is closed
 * (open-in-view: false) — confirmed live via a real HttpMessageNotWritableException.
 */
public record VariableResponse(
        Long id,
        String name,
        VariableType type,
        String defaultValue,
        Long templateVersionId
) {
    public static VariableResponse of(Variable v) {
        return new VariableResponse(
                v.getId(), v.getName(), v.getType(), v.getDefaultValue(), v.getTemplateVersion().getId());
    }
}
