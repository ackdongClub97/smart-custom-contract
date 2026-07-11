package com.scp.platform.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.scp.platform.common.exception.IllegalStateTransitionException;
import com.scp.platform.common.exception.InvalidRequestException;
import com.scp.platform.common.exception.NotContractCounterpartyException;
import com.scp.platform.template.Template;
import com.scp.platform.templateversion.TemplateVersion;
import org.junit.jupiter.api.Test;

/**
 * Covers the counterparty approval workflow: only the designated counterparty (not the
 * author, not an arbitrary third party) may approve/reject, a rejection always needs a
 * reason, and a decision can only be made once (while PENDING) — see PLANNING.md 9
 * "Contract 상태".
 */
class ContractTest {

    private static final Long AUTHOR_ID = 1L;
    private static final Long COUNTERPARTY_ID = 2L;
    private static final Long STRANGER_ID = 3L;

    private TemplateVersion publishedVersion() {
        TemplateVersion version = new TemplateVersion(new Template("용역 계약서", "용역"), 1, "<p>{{price}}</p>", AUTHOR_ID);
        version.requestReview(AUTHOR_ID);
        version.approve(COUNTERPARTY_ID);
        version.publish();
        return version;
    }

    private Contract pendingContract() {
        Contract contract = new Contract(publishedVersion(), AUTHOR_ID, COUNTERPARTY_ID);
        contract.markPending("s3/key.pdf");
        return contract;
    }

    @Test
    void authorCannotBeTheirOwnCounterparty() {
        assertThatThrownBy(() -> new Contract(publishedVersion(), AUTHOR_ID, AUTHOR_ID))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void newContractStartsAsGenerating() {
        Contract contract = new Contract(publishedVersion(), AUTHOR_ID, COUNTERPARTY_ID);
        assertThat(contract.getStatus()).isEqualTo(ContractStatus.GENERATING);
        assertThat(contract.getPdfUrl()).isNull();
    }

    @Test
    void markPendingRecordsThePdfUrlAndMovesToPending() {
        Contract contract = new Contract(publishedVersion(), AUTHOR_ID, COUNTERPARTY_ID);
        contract.markPending("s3/key.pdf");

        assertThat(contract.getStatus()).isEqualTo(ContractStatus.PENDING);
        assertThat(contract.getPdfUrl()).isEqualTo("s3/key.pdf");
    }

    @Test
    void markGenerationFailedNeverTouchesPendingOrLater() {
        Contract contract = new Contract(publishedVersion(), AUTHOR_ID, COUNTERPARTY_ID);
        contract.markGenerationFailed();

        assertThat(contract.getStatus()).isEqualTo(ContractStatus.GENERATION_FAILED);
        assertThat(contract.getPdfUrl()).isNull();
    }

    @Test
    void counterpartyCanApprovePendingContract() {
        Contract contract = pendingContract();

        contract.approve(COUNTERPARTY_ID);

        assertThat(contract.getStatus()).isEqualTo(ContractStatus.COMPLETED);
        assertThat(contract.getDecidedAt()).isNotNull();
    }

    @Test
    void authorCannotApproveTheirOwnContract() {
        Contract contract = pendingContract();

        assertThatThrownBy(() -> contract.approve(AUTHOR_ID))
                .isInstanceOf(NotContractCounterpartyException.class);
        assertThat(contract.getStatus()).isEqualTo(ContractStatus.PENDING);
    }

    @Test
    void anUnrelatedUserCannotApprove() {
        Contract contract = pendingContract();

        assertThatThrownBy(() -> contract.approve(STRANGER_ID))
                .isInstanceOf(NotContractCounterpartyException.class);
    }

    @Test
    void counterpartyCanRejectWithAReason() {
        Contract contract = pendingContract();

        contract.reject(COUNTERPARTY_ID, "금액 조건이 맞지 않습니다.");

        assertThat(contract.getStatus()).isEqualTo(ContractStatus.FAILED);
        assertThat(contract.getRejectionReason()).isEqualTo("금액 조건이 맞지 않습니다.");
        assertThat(contract.getDecidedAt()).isNotNull();
    }

    @Test
    void rejectingWithoutAReasonIsRejected() {
        Contract contract = pendingContract();

        assertThatThrownBy(() -> contract.reject(COUNTERPARTY_ID, null))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> contract.reject(COUNTERPARTY_ID, "   "))
                .isInstanceOf(InvalidRequestException.class);
        assertThat(contract.getStatus()).isEqualTo(ContractStatus.PENDING);
    }

    @Test
    void anUnrelatedUserCannotReject() {
        Contract contract = pendingContract();

        assertThatThrownBy(() -> contract.reject(STRANGER_ID, "사유"))
                .isInstanceOf(NotContractCounterpartyException.class);
    }

    @Test
    void cannotDecideOnAContractThatIsStillGenerating() {
        Contract contract = new Contract(publishedVersion(), AUTHOR_ID, COUNTERPARTY_ID);

        assertThatThrownBy(() -> contract.approve(COUNTERPARTY_ID))
                .isInstanceOf(IllegalStateTransitionException.class);
    }

    @Test
    void cannotDecideTwice() {
        Contract contract = pendingContract();
        contract.approve(COUNTERPARTY_ID);

        assertThatThrownBy(() -> contract.reject(COUNTERPARTY_ID, "번복 시도"))
                .isInstanceOf(IllegalStateTransitionException.class);
    }
}
