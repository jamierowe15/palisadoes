// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.payments;

import static org.junit.jupiter.api.Assertions.*;

import ca.palisadoes.payments.MintWorkflow.Progress;
import ca.palisadoes.payments.MintWorkflow.Request;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.failure.ApplicationFailure;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.testing.WorkflowReplayer;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Runs against Temporal's in-memory server, which skips waiting: a one-day timeout takes milliseconds. */
class MintWorkflowTest {

    static final Request PAYMENT = new Request("p1", "ACC-1", "Nadia Brown", "0x" + "1".repeat(40), 500, "maker");

    /** Records every step, and can be told to fail. */
    static class FakeSteps implements MintActivities {
        final List<String> calls = new CopyOnWriteArrayList<>();
        final AtomicInteger outagesLeft = new AtomicInteger();
        volatile String refuse = "";

        private void step(String name) {
            if (name.equals("mint") && outagesLeft.getAndDecrement() > 0) {
                throw new IllegalStateException("gateway is down");
            }
            calls.add(name);
            if (name.equals(refuse)) {
                throw ApplicationFailure.newNonRetryableFailure("no", "Rejected");
            }
        }

        @Override public String screen(String customer) { return customer.contains("Blackwater") ? "Sanctions match" : ""; }
        @Override public long approvalAbove() { return 1_000; }
        @Override public void hold(Request r) { step("hold"); }
        @Override public void mint(Request r) { step("mint"); }
        @Override public String awaitFinality(String id) { step("finality"); return "0xabc"; }
        @Override public void settle(Request r) { step("settle"); }
        @Override public void release(Request r) { step("release"); }
    }

    TestWorkflowEnvironment env;
    FakeSteps steps;

    @BeforeEach
    void start() {
        env = TestWorkflowEnvironment.newInstance();
        steps = new FakeSteps();
        var worker = env.newWorker(MintWorkflow.TASK_QUEUE);
        worker.registerWorkflowImplementationTypes(MintWorkflowImpl.class);
        worker.registerActivitiesImplementations(steps);
        env.start();
    }

    @AfterEach
    void stop() {
        env.close();
    }

    private MintWorkflow workflow() {
        return env.getWorkflowClient().newWorkflowStub(MintWorkflow.class,
                WorkflowOptions.newBuilder().setTaskQueue(MintWorkflow.TASK_QUEUE).setWorkflowId("mint-test").build());
    }

    @Test
    void happyPath() {
        assertEquals("SETTLED", workflow().run(PAYMENT).state());
        assertEquals(List.of("hold", "mint", "finality", "settle"), steps.calls);
    }

    @Test
    void anOutageDelaysThePaymentButNeverLosesIt() {
        steps.outagesLeft.set(25);
        assertEquals("SETTLED", workflow().run(PAYMENT).state());
        assertEquals(List.of("hold", "mint", "finality", "settle"), steps.calls);
    }

    @Test
    void refusedMintGivesTheMoneyBack() {
        steps.refuse = "finality";
        assertEquals("RELEASED", workflow().run(PAYMENT).state());
        assertEquals(List.of("hold", "mint", "finality", "release"), steps.calls);
    }

    @Test
    void refusedHoldTouchesNothingElse() {
        steps.refuse = "hold";
        assertEquals("REJECTED", workflow().run(PAYMENT).state());
        assertEquals(List.of("hold"), steps.calls);
    }

    @Test
    void sanctionedCustomerNeverReachesTheLedger() {
        var bad = new Request("p2", "ACC-1", "Viktor Blackwater", PAYMENT.wallet(), 500, "maker");
        assertEquals("REJECTED", workflow().run(bad).state());
        assertTrue(steps.calls.isEmpty());
    }

    @Test
    void largePaymentNeedsASecondPerson() {
        var large = new Request("p3", "ACC-1", "Nadia Brown", PAYMENT.wallet(), 5_000, "maker");
        MintWorkflow workflow = workflow();
        WorkflowClient.start(workflow::run, large);
        env.sleep(Duration.ofMinutes(5));
        workflow.approve("maker");
        env.sleep(Duration.ofMinutes(5));
        assertEquals("WAITING_FOR_APPROVAL", workflow.progress().state());
        workflow.approve("checker");
        assertEquals("SETTLED", WorkflowStub.fromTyped(workflow).getResult(Progress.class).state());
    }

    @Test
    void approvalTimesOutAfterADay() {
        var large = new Request("p3", "ACC-1", "Nadia Brown", PAYMENT.wallet(), 5_000, "maker");
        assertEquals("REJECTED", workflow().run(large).state());
        assertTrue(steps.calls.isEmpty());
    }

    /** Replays a finished run against today's code. If a change breaks payments already in flight, this fails. */
    @Test
    void codeCanReplayARecordedPayment() throws Exception {
        steps.outagesLeft.set(2);
        MintWorkflow workflow = workflow();
        workflow.run(PAYMENT);
        var history = env.getWorkflowClient().fetchHistory("mint-test");
        WorkflowReplayer.replayWorkflowExecution(history, MintWorkflowImpl.class);
    }
}
