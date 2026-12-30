// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.starter;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

/** Moves outbox rows to Kafka. If it stops between sending and marking, the event goes out twice and the inbox drops the copy. */
public class OutboxRelay {

    public static final String ID_HEADER = "event-id";
    public static final String TYPE_HEADER = "event-type";

    private record Row(UUID id, String topic, String messageKey, String type, String payload) {}

    private final JdbcClient jdbc;
    private final KafkaTemplate<String, String> kafka;

    public OutboxRelay(JdbcClient jdbc, KafkaTemplate<String, String> kafka) {
        this.jdbc = jdbc;
        this.kafka = kafka;
    }

    /**
     * The advisory lock lets one instance relay at a time. "for update skip locked" would let several run, but
     * could then send two events for the same account out of order.
     */
    @Scheduled(fixedDelayString = "${palisadoes.outbox.poll-ms:200}")
    @Transactional
    public void relay() throws Exception {
        if (!jdbc.sql("select pg_try_advisory_xact_lock(730071)").query(Boolean.class).single()) {
            return;
        }
        List<Row> rows = jdbc.sql("""
                select id, topic, message_key, type, payload from outbox
                where published_at is null order by seq limit 200""").query(Row.class).list();
        List<CompletableFuture<?>> sends = new ArrayList<>();
        for (Row row : rows) {
            var message = new ProducerRecord<>(row.topic(), row.messageKey(), row.payload());
            message.headers().add(ID_HEADER, row.id().toString().getBytes(StandardCharsets.UTF_8));
            message.headers().add(TYPE_HEADER, row.type().getBytes(StandardCharsets.UTF_8));
            sends.add(kafka.send(message));
        }
        CompletableFuture.allOf(sends.toArray(CompletableFuture[]::new)).get(10, TimeUnit.SECONDS);
        if (!rows.isEmpty()) {
            jdbc.sql("update outbox set published_at = now() where id in (:ids)")
                    .param("ids", rows.stream().map(Row::id).toList()).update();
        }
    }
}
