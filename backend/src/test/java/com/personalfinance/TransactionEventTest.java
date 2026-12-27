package com.personalfinance;

import com.personalfinance.enums.TransactionKind;
import com.personalfinance.enums.TransactionStatus;
import com.personalfinance.model.TransactionEvent;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class TransactionEventTest {
    @Test
    void revisionPreservesThePlannedDateAfterPosting() {
        var planned = LocalDate.of(2025, 1, 1);
        var event = new TransactionEvent(1L, TransactionKind.TRANSFER, TransactionStatus.UPCOMING,
                BigDecimal.TEN, "INR", null, null, UUID.randomUUID(), "original");
        event.revise(BigDecimal.TEN, "INR", null, null, planned, "Plan", null);
        event.transition(TransactionStatus.POSTED, planned.plusDays(1));
        event.revise(BigDecimal.ONE, "INR", null, planned.plusDays(2), null, "Corrected", null);
        assertThat(event.getTransactionDate()).isEqualTo(planned.plusDays(2));
        assertThat(event.getExpectedDate()).isEqualTo(planned);
        assertThat(event.getStatus()).isEqualTo(TransactionStatus.POSTED);
        assertThat(event.getKind()).isEqualTo(TransactionKind.TRANSFER);
    }

    @Test
    void voidingRetainsThePostingDateAndIsTerminal() {
        var expense = new TransactionEvent(1L, TransactionKind.EXPENSE, TransactionStatus.POSTED,
                BigDecimal.TEN, "INR", LocalDate.EPOCH, null, UUID.randomUUID(), "original");
        var refund = expense.refund(BigDecimal.ONE, LocalDate.EPOCH.plusDays(1), UUID.randomUUID(), "refund", null);
        assertThat(refund.editable()).isFalse();
        refund.transition(TransactionStatus.VOIDED, null);
        assertThat(refund.getTransactionDate()).isEqualTo(LocalDate.EPOCH.plusDays(1));
        for (var next : TransactionStatus.values()) {
            assertThatIllegalStateException().isThrownBy(() -> refund.transition(next, null));
        }
        expense.transition(TransactionStatus.VOIDED, null);
        assertThatIllegalStateException().isThrownBy(() ->
                expense.refund(BigDecimal.ONE, LocalDate.EPOCH, UUID.randomUUID(), "late", null));
    }

    @Test
    void terminalEventsAndOpeningsRejectOrdinaryEdits() {
        for (var status : List.of(TransactionStatus.POSTED, TransactionStatus.CANCELLED, TransactionStatus.VOIDED)) {
            var kind = status == TransactionStatus.POSTED ? TransactionKind.OPENING_BALANCE : TransactionKind.TRANSFER;
            var event = new TransactionEvent(1L, kind, status, BigDecimal.TEN, "INR", LocalDate.EPOCH,
                    null, UUID.randomUUID(), "original");
            assertThatIllegalStateException().isThrownBy(() ->
                    event.revise(BigDecimal.ONE, "INR", null, LocalDate.EPOCH, null, "Changed", null));
            assertThat(event.getAmount()).isEqualByComparingTo(BigDecimal.TEN);
        }
    }
}
