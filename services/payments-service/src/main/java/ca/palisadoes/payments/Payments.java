// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.payments;

import ca.palisadoes.payments.MintWorkflow.Progress;
import ca.palisadoes.payments.MintWorkflow.Request;
import ca.palisadoes.starter.ErrorResponses.Refused;
import io.temporal.api.enums.v1.WorkflowIdReusePolicy;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionAlreadyStarted;
import io.temporal.client.WorkflowNotFoundException;
import io.temporal.client.WorkflowOptions;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class Payments {

    private final WorkflowClient temporal;

    public Payments(WorkflowClient temporal) {
        this.temporal = temporal;
    }

    /** Safe to call again: the same request returns the payment already running. A different one is refused. */
    public Progress submit(Request request) {
        MintWorkflow workflow = temporal.newWorkflowStub(MintWorkflow.class, WorkflowOptions.newBuilder()
                .setWorkflowId(workflowId(request.id()))
                .setTaskQueue(MintWorkflow.TASK_QUEUE)
                .setWorkflowIdReusePolicy(WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_REJECT_DUPLICATE)
                .build());
        try {
            WorkflowClient.start(workflow::run, request);
            return new Progress(request, "RECEIVED", "");
        } catch (WorkflowExecutionAlreadyStarted e) {
            Progress existing = progress(request.id());
            if (existing.request() != null && !existing.request().equals(request)) {
                throw new Refused(HttpStatus.UNPROCESSABLE_ENTITY, "This payment id was used for a different payment");
            }
            return existing;
        }
    }

    public Progress progress(String id) {
        try {
            return stub(id).progress();
        } catch (WorkflowNotFoundException e) {
            throw new Refused(HttpStatus.NOT_FOUND, "No payment " + id);
        }
    }

    public void approve(String id, String approver) {
        Progress now = progress(id);
        if (now.request() != null && approver.equals(now.request().requestedBy())) {
            throw new Refused(HttpStatus.FORBIDDEN, "You cannot approve your own payment");
        }
        stub(id).approve(approver);
    }

    private MintWorkflow stub(String id) {
        return temporal.newWorkflowStub(MintWorkflow.class, workflowId(id));
    }

    private static String workflowId(String id) {
        return "mint-" + id;
    }
}
