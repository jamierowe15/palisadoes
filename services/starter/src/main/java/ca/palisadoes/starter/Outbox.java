// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.starter;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional outbox and inbox. The event is a row in the same transaction as the business change, so both
 * happen or neither does. A Kafka send inside the transaction could not promise that.
 */
public class Outbox {

    private final JdbcClient jdbc;

    public Outbox(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** MANDATORY: calling this outside a transaction is a bug, and fails at once. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(String topic, String key, String type, String payload) {
        jdbc.sql("insert into outbox (id, topic, message_key, type, payload) values (?, ?, ?, ?, ?)")
                .params(UUID.randomUUID(), topic, key, type, payload).update();
    }

    /** False when this message was already handled. Kafka delivers at least once, so repeats are normal. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean firstTime(String messageId) {
        return jdbc.sql("insert into inbox (message_id) values (?) on conflict do nothing").param(messageId).update() == 1;
    }
}
