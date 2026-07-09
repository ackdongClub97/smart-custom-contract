package com.scp.platform.contract;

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
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * References TemplateVersion, never Template directly, so a contract's content stays
 * pinned to the version it was issued against even after the template is revised
 * further (see PLANNING.md 8 "ERD 설계 포인트").
 */
@Getter
@Entity
@Table(name = "contract")
@NoArgsConstructor
public class Contract {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_version_id", nullable = false, updatable = false)
    private TemplateVersion templateVersion;

    @Column(nullable = false, updatable = false)
    private Long memberId;

    /** S3 object key, not a public URL — see S3StorageService. */
    private String pdfUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ContractStatus status;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Contract(TemplateVersion templateVersion, Long memberId) {
        this.templateVersion = templateVersion;
        this.memberId = memberId;
        this.status = ContractStatus.PENDING;
        this.createdAt = LocalDateTime.now();
    }

    public void markCompleted(String pdfUrl) {
        this.pdfUrl = pdfUrl;
        this.status = ContractStatus.COMPLETED;
    }

    public void markFailed() {
        this.status = ContractStatus.FAILED;
    }
}
