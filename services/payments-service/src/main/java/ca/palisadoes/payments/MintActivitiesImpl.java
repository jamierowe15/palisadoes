// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.payments;

import ca.palisadoes.core.SanctionsScreen;
import ca.palisadoes.payments.ServiceClient.Rejected;
import io.temporal.activity.Activity;
import io.temporal.failure.ApplicationFailure;
import io.temporal.spring.boot.ActivityImpl;
import org.springframework.stereotype.Component;

@Component
@ActivityImpl(taskQueues = MintWorkflow.TASK_QUEUE)
public class MintActivitiesImpl implements MintActivities {

    private final ServiceClient services;
    private final PaymentsApplication.Settings settings;
    private final SanctionsScreen sanctions;

    public MintActivitiesImpl(ServiceClient services, PaymentsApplication.Settings settings) {
        this.services = services;
        this.settings = settings;
        this.sanctions = new SanctionsScreen(settings.sanctioned(), 0.85);
    }

    @Override
    public String screen(String customer) {
        return sanctions.check(customer).map(hit -> "Sanctions match: " + hit.listedName()).orElse("");
    }

    @Override
    public long approvalAbove() {
        return settings.approvalAbove();
    }

    @Override
    public void hold(MintWorkflow.Request r) {
        finalIfRejected(() -> services.hold(r.id(), r.account(), r.amount()));
    }

    @Override
    public void mint(MintWorkflow.Request r) {
        finalIfRejected(() -> services.mint(r.id(), r.wallet(), r.amount()));
    }

    @Override
    public String awaitFinality(String paymentId) {
        while (true) {
            var status = services.mintStatus(paymentId);
            switch (status.status()) {
                case "FINAL" -> {
                    return status.txHash();
                }
                case "FAILED" -> throw ApplicationFailure.newNonRetryableFailure("The chain refused the mint", "Rejected");
                default -> {
                    // The heartbeat tells Temporal this worker is alive. If it stops, another worker takes over.
                    Activity.getExecutionContext().heartbeat(status.status());
                    pause();
                }
            }
        }
    }

    @Override
    public void settle(MintWorkflow.Request r) {
        finalIfRejected(() -> services.settle(r.id(), r.account(), r.amount()));
    }

    @Override
    public void release(MintWorkflow.Request r) {
        finalIfRejected(() -> services.release(r.id(), r.account(), r.amount()));
    }

    private static void finalIfRejected(Runnable call) {
        try {
            call.run();
        } catch (Rejected e) {
            throw ApplicationFailure.newNonRetryableFailure(e.getMessage(), "Rejected");
        }
    }

    private static void pause() {
        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Worker is stopping", e);
        }
    }
}
