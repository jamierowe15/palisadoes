// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.payments;

import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.spring.boot.WorkflowImpl;
import io.temporal.workflow.Workflow;
import java.time.Duration;

/**
 * An orchestrated saga: screen, hold, mint, settle, with a release to compensate. Temporal records each step, so
 * after a crash another worker replays the record and carries on from the same line.
 *
 * <p>This code must behave the same on every replay: no clocks, no random numbers, no network calls.
 */
@WorkflowImpl(taskQueues = MintWorkflow.TASK_QUEUE)
public class MintWorkflowImpl implements MintWorkflow {

    private final MintActivities steps = Workflow.newActivityStub(MintActivities.class, ActivityOptions.newBuilder()
            .setStartToCloseTimeout(Duration.ofSeconds(15))
            // No attempt limit. An outage delays a payment; it must not leave one half done.
            .setRetryOptions(RetryOptions.newBuilder().setInitialInterval(Duration.ofMillis(500))
                    .setMaximumInterval(Duration.ofSeconds(30)).build())
            .build());

    private final MintActivities waiting = Workflow.newActivityStub(MintActivities.class, ActivityOptions.newBuilder()
            .setStartToCloseTimeout(Duration.ofHours(6))
            .setHeartbeatTimeout(Duration.ofSeconds(10))
            .build());

    private Request request;
    private String approver;
    private String state = "RECEIVED";
    private String detail = "";

    @Override
    public Progress run(Request request) {
        this.request = request;

        String problem = steps.screen(request.customer());
        if (!problem.isEmpty()) {
            return finish("REJECTED", problem);
        }
        // Workflows already running when approvals were added replay the old path.
        int version = Workflow.getVersion("maker-checker", Workflow.DEFAULT_VERSION, 1);
        if (version >= 1 && request.amount() > steps.approvalAbove()) {
            state = "WAITING_FOR_APPROVAL";
            if (!Workflow.await(Duration.ofDays(1), () -> approver != null)) {
                return finish("REJECTED", "Nobody approved it within a day");
            }
        }
        try {
            steps.hold(request);
        } catch (ActivityFailure e) {
            return finish("REJECTED", reason(e));
        }
        state = "HELD";

        String txHash;
        try {
            steps.mint(request);
            state = "MINTING";
            txHash = waiting.awaitFinality(request.id());
        } catch (ActivityFailure e) {
            // Only a definite "no" arrives here, because everything uncertain is retried. So releasing is safe.
            steps.release(request);
            return finish("RELEASED", reason(e));
        }
        // The tokens exist. From here the only way is forward.
        state = "MINTED";
        steps.settle(request);
        return finish("SETTLED", txHash);
    }

    @Override
    public void approve(String approver) {
        // Maker-checker: the person who asked cannot be the person who approves.
        if (request != null && !approver.equals(request.requestedBy())) {
            this.approver = approver;
        }
    }

    @Override
    public Progress progress() {
        return new Progress(request, state, detail);
    }

    private Progress finish(String state, String detail) {
        this.state = state;
        this.detail = detail;
        return progress();
    }

    private static String reason(ActivityFailure e) {
        return e.getCause() == null ? e.getMessage() : e.getCause().getMessage();
    }
}
