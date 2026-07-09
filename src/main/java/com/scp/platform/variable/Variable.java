package com.scp.platform.variable;

import com.scp.platform.common.exception.ImmutableVersionException;
import com.scp.platform.templateversion.TemplateVersion;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Variables belong to a TemplateVersion, not a Template, so a version's variable set
 * (add/remove/type change) can differ from earlier or later versions of the same
 * template (see PLANNING.md 8 "ERD 설계 포인트").
 */
@Getter
@Entity
@Table(name = "variable")
@NoArgsConstructor
public class Variable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VariableType type;

    private String defaultValue;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_version_id", nullable = false)
    private TemplateVersion templateVersion;

    public Variable(String name, VariableType type, String defaultValue, TemplateVersion templateVersion) {
        if (templateVersion.getStatus().isContentLocked()) {
            throw new ImmutableVersionException(
                    "PUBLISHED/ARCHIVED 버전에는 변수를 추가할 수 없습니다. 새 버전을 생성하세요.");
        }
        this.name = name;
        this.type = type;
        this.defaultValue = defaultValue;
        this.templateVersion = templateVersion;
    }
}
