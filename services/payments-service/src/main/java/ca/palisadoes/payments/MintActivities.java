// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.payments;

import io.temporal.activity.ActivityInterface;

/** The steps that touch the outside world. Temporal may run any of them again, so each one is safe to repeat. */
@ActivityInterface
public interface MintActivities {

    /** Empty when the customer is clear, otherwise the reason to refuse. */
    String screen(String customer);

    long approvalAbove();

    void hold(MintWorkflow.Request request);

    void mint(MintWorkflow.Request request);

    /** Returns the transaction hash once the mint can no longer be undone. */
    String awaitFinality(String paymentId);

    void settle(MintWorkflow.Request request);

    void release(MintWorkflow.Request request);
}
