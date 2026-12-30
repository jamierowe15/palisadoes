// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.ledger;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;

import ca.palisadoes.core.JournalEntry;
import ca.palisadoes.core.Money;
import ca.palisadoes.starter.ErrorResponses.Refused;
import ca.palisadoes.starter.Outbox;
import ca.palisadoes.starter.OutboxRelay;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

@SpringBootTest(properties = "JWT_PUBLIC_KEY=classpath:/test.pub.pem")
@Testcontainers
class LedgerIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @Container
    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.9.1");

    @Autowired LedgerService ledger;
    @Autowired AuditTrail audit;
    @Autowired Outbox outbox;
    @Autowired Bookkeeper books;
    @Autowired JdbcClient jdbc;
    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired TransactionTemplate tx;

    String account;

    @BeforeEach
    void openAccount() {
        account = "ACC-" + UUID.randomUUID();
        ledger.open(account, "Nadia Brown", "0x" + "1".repeat(40), Money.cad(100_000));
    }

    @Test
    void samePaymentSentAThousandTimesBooksOnce() {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 1_000; i++) {
                executor.submit(() -> retryingWhenPoolIsBusy(() -> ledger.hold("same-" + account, account, Money.cad(500))));
            }
        }
        assertEquals(99_500, balance());
    }

    @Test
    void concurrentPaymentsNeverOverdraw() {
        var accepted = new AtomicInteger();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 200; i++) {
                String ref = account + "-" + i;
                executor.submit(() -> retryingWhenPoolIsBusy(() -> {
                    try {
                        ledger.hold(ref, account, Money.cad(1_000));
                        accepted.incrementAndGet();
                    } catch (Refused expectedOnceEmpty) {
                        // insufficient funds
                    }
                }));
            }
        }
        assertEquals(100, accepted.get());
        assertEquals(0, balance());
    }

    @Test
    void sameReferenceWithAnotherAmountIsRefused() {
        ledger.hold(account, account, Money.cad(500));
        assertThrows(Refused.class, () -> ledger.hold(account, account, Money.cad(501)));
    }

    @Test
    void aSettledPaymentCannotBeReleased() {
        ledger.hold(account, account, Money.cad(500));
        ledger.settle(account, Money.cad(500));
        assertThrows(Refused.class, () -> ledger.release(account, account, Money.cad(500)));
        assertEquals(99_500, balance());
    }

    @Test
    void refusedWorkRollsBackButItsAuditLineStays() {
        String marker = "attempt " + account;
        assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(status -> {
            books.book(JournalEntry.move("doomed:" + account, account, "CASH-DESK", Money.cad(5)));
            audit.record("teller", marker);
            throw new IllegalStateException("something broke");
        }));
        assertEquals(100_000, balance());
        assertEquals(1, jdbc.sql("select count(*) from audit_line where action = ?").param(marker).query(Long.class).single());
        assertTrue(audit.firstBreak().isEmpty());
    }

    @Test
    void outboxOutsideATransactionIsABug() {
        assertThrows(IllegalTransactionStateException.class, () -> outbox.publish("t", "k", "x", "{}"));
    }

    @Test
    void duplicateBurnEventPaysOnce() {
        ledger.redeem("r-" + account, account, Money.cad(700));
        String eventId = UUID.randomUUID().toString();
        for (int i = 0; i < 3; i++) {
            send(eventId, "redemption.burned", "{\"id\":\"r-" + account + "\",\"newField\":true}");
        }
        await().atMost(Duration.ofSeconds(30)).until(() -> "PAID".equals(ledger.redemption("r-" + account).status()));
        await().during(Duration.ofSeconds(1)).until(() -> balance() == 100_700);
    }

    @Test
    void closedAccountAsksForItsTokensBack() {
        ledger.redeem("r-" + account, account, Money.cad(700));
        ledger.close(account);
        ledger.tokensBurned(UUID.randomUUID().toString(), "r-" + account);
        assertEquals("CREDIT_FAILED", ledger.redemption("r-" + account).status());
        assertEquals(1, jdbc.sql("select count(*) from outbox where type = 'redemption.credit-failed' and message_key = ?")
                .param(account).query(Long.class).single());
    }

    @Test
    void poisonMessageIsSetAsideAndTheNextOneStillWorks() {
        ledger.redeem("r-" + account, account, Money.cad(700));
        send("poison-" + account, "redemption.burned", "this is not json");
        send(UUID.randomUUID().toString(), "redemption.burned", "{\"id\":\"r-" + account + "\"}");
        await().atMost(Duration.ofSeconds(30)).until(() -> "PAID".equals(ledger.redemption("r-" + account).status()));

        var props = Map.<String, Object>of("bootstrap.servers", KAFKA.getBootstrapServers(), "group.id", account,
                "auto.offset.reset", "earliest");
        var text = new org.apache.kafka.common.serialization.StringDeserializer();
        try (var reader = new org.apache.kafka.clients.consumer.KafkaConsumer<>(props, text, text)) {
            reader.subscribe(java.util.List.of("chain.redemptions.dead"));
            await().atMost(Duration.ofSeconds(30)).until(() -> {
                for (var message : reader.poll(Duration.ofSeconds(1))) {
                    if ("this is not json".equals(message.value())) {
                        return true;
                    }
                }
                return false;
            });
        }
    }

    private void send(String eventId, String type, String payload) {
        var message = new ProducerRecord<>("chain.redemptions", account, payload);
        message.headers().add(OutboxRelay.ID_HEADER, eventId.getBytes());
        message.headers().add(OutboxRelay.TYPE_HEADER, type.getBytes());
        kafka.send(message).join();
    }

    private long balance() {
        return ledger.account(account).getBalance();
    }

    /** 1,000 callers share 16 connections, so some time out waiting. A real caller would retry, and so does this. */
    private static void retryingWhenPoolIsBusy(Runnable work) {
        while (true) {
            try {
                work.run();
                return;
            } catch (org.springframework.transaction.CannotCreateTransactionException busy) {
                Thread.yield();
            }
        }
    }
}
