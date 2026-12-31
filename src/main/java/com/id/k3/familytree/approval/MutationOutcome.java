package com.id.k3.familytree.approval;

import com.id.k3.familytree.approval.dto.ChangeRequestResponse;

/**
 * Result of a write operation that either applied immediately or was queued for admin approval.
 */
public sealed interface MutationOutcome<T> {

    record Applied<T>(T result) implements MutationOutcome<T> {}

    record PendingApproval<T>(ChangeRequestResponse changeRequest) implements MutationOutcome<T> {}

    static <T> MutationOutcome<T> applied(T result) {
        return new Applied<>(result);
    }

    static MutationOutcome<Void> appliedVoid() {
        return new Applied<>(null);
    }

    static <T> MutationOutcome<T> pending(ChangeRequestResponse changeRequest) {
        return new PendingApproval<>(changeRequest);
    }
}
