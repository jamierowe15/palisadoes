// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.ledger;

import ca.palisadoes.starter.OutboxRelay;
import ca.palisadoes.starter.PoisonMessage;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/** Hears from the chain gateway. The key is the account, so one customer's events arrive in order. */
@Component
class ChainEvents {

    private final LedgerService ledger;

    ChainEvents(LedgerService ledger) {
        this.ledger = ledger;
    }

    @KafkaListener(topics = "chain.redemptions", concurrency = "3")
    void on(@Payload String payload, @Header(OutboxRelay.ID_HEADER) String eventId,
            @Header(OutboxRelay.TYPE_HEADER) String type) {
        String id = EventJson.field(payload, "id");
        switch (type) {
            case "redemption.burned" -> ledger.tokensBurned(eventId, id);
            case "redemption.burn-failed" -> ledger.burnFailed(eventId, id);
            default -> throw new PoisonMessage("Unknown event " + type, null);
        }
    }
}
