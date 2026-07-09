package com.scp.platform.template;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Template intentionally has no status column. Whether it is "published" is
 * derived from its TemplateVersions (see TemplateVersionRepository#findPublishedVersion),
 * so the two can never fall out of sync.
 */
@Getter
@Entity
@Table(name = "template")
@NoArgsConstructor
public class Template {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Template(String title) {
        this.title = title;
        this.createdAt = LocalDateTime.now();
    }

    public void rename(String title) {
        this.title = title;
    }
}
