// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.payments;

import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/** Turns a bank deposit into tokens. The payment id is the workflow id, so one payment can only have one workflow. */
@WorkflowInterface
public interface MintWorkflow {

    String TASK_QUEUE = "mints";

    record Request(String id, String account, String customer, String wallet, long amount, String requestedBy) {}

    record Progress(Request request, String state, String detail) {}

    @WorkflowMethod
    Progress run(Request request);

    @SignalMethod
    void approve(String approver);

    @QueryMethod
    Progress progress();
}
