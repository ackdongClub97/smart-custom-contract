package com.scp.platform.contract;

import com.scp.platform.common.exception.IllegalStateTransitionException;
import com.scp.platform.common.exception.InvalidRequestException;
import com.scp.platform.common.exception.NotContractCounterpartyException;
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

    /**
     * The other contracting party — the one who must approve/reject (see #approve,
     * #reject). Referenced by id only, same convention as memberId (no @ManyToOne to
     * User — see PLANNING.md 8 "ERD 설계 포인트").
     */
    @Column(nullable = false, updatable = false)
    private Long counterpartyId;

    /** S3 object key, not a public URL — see S3StorageService. */
    private String pdfUrl;

    // Bare @Enumerated(STRING) lets Hibernate infer a native MySQL ENUM(...) column from
    // whatever constants existed the first time the table was created — ddl-auto: update
    // never widens that ENUM's allowed values afterward, so adding GENERATING/
    // GENERATION_FAILED later silently truncated inserts ("Data truncated for column
    // 'status'") against any table created before this change. VARCHAR sidesteps the
    // whole class of problem for any future enum constants too.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "VARCHAR(30)")
    private ContractStatus status;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime decidedAt;
    private String rejectionReason;

    public Contract(TemplateVersion templateVersion, Long memberId, Long counterpartyId) {
        if (counterpartyId.equals(memberId)) {
            throw new InvalidRequestException("계약 작성자와 계약 상대방은 같을 수 없습니다.");
        }
        this.templateVersion = templateVersion;
        this.memberId = memberId;
        this.counterpartyId = counterpartyId;
        this.status = ContractStatus.GENERATING;
        this.createdAt = LocalDateTime.now();
    }

    /** PDF render + S3 upload succeeded — now waiting on the counterparty's decision. */
    public void markPending(String pdfUrl) {
        this.pdfUrl = pdfUrl;
        this.status = ContractStatus.PENDING;
    }

    /** The render/upload pipeline itself failed — a system error, not a counterparty decision. */
    public void markGenerationFailed() {
        this.status = ContractStatus.GENERATION_FAILED;
    }

    public void approve(Long deciderId) {
        requireCounterparty(deciderId);
        requirePending();
        this.status = ContractStatus.COMPLETED;
        this.decidedAt = LocalDateTime.now();
    }

    public void reject(Long deciderId, String reason) {
        requireCounterparty(deciderId);
        requirePending();
        if (reason == null || reason.isBlank()) {
            throw new InvalidRequestException("거부 사유는 필수입니다.");
        }
        this.status = ContractStatus.FAILED;
        this.decidedAt = LocalDateTime.now();
        this.rejectionReason = reason;
    }

    private void requireCounterparty(Long deciderId) {
        if (!this.counterpartyId.equals(deciderId)) {
            throw new NotContractCounterpartyException("계약 상대방만 이 계약을 승인/거부할 수 있습니다.");
        }
    }

    private void requirePending() {
        if (this.status != ContractStatus.PENDING) {
            throw new IllegalStateTransitionException(
                    "대기(PENDING) 중인 계약만 승인/거부할 수 있습니다. 현재 상태: " + status);
        }
    }
}
