// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.chain;

import ca.palisadoes.starter.ErrorResponses.Refused;
import ca.palisadoes.starter.OutboxRelay;
import ca.palisadoes.starter.PoisonMessage;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** The gateway's half of the redemption saga. Repeats are harmless: the reference finds the existing transaction. */
@Component
class RedemptionRequests {

    private final TransactionDesk desk;
    private final TransactionTemplate tx;
    private final ObjectMapper json = new ObjectMapper();

    RedemptionRequests(TransactionDesk desk, TransactionTemplate tx) {
        this.desk = desk;
        this.tx = tx;
    }

    @KafkaListener(topics = "ledger.redemptions", concurrency = "3")
    void on(@Payload String payload, @Header(OutboxRelay.TYPE_HEADER) String type) {
        String id;
        String account;
        String wallet;
        long amount;
        try {
            JsonNode event = json.readTree(payload);
            id = event.required("id").asText();
            account = event.required("account").asText();
            wallet = event.required("wallet").asText();
            amount = event.required("amount").asLong();
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new PoisonMessage("Unusable redemption event", e);
        }
        switch (type) {
            case "redemption.requested" -> {
                try {
                    desk.burn(id, wallet, amount, account);
                } catch (Refused e) {
                    tx.executeWithoutResult(status -> desk.announce(id, account, "redemption.burn-failed"));
                }
            }
            // Compensation: the money could not be paid out, so the customer gets the tokens back.
            case "redemption.credit-failed" -> desk.mint("refund-" + id, wallet, amount);
            default -> throw new PoisonMessage("Unknown event " + type, null);
        }
    }
}
