package ca.palisadoes.ledger;

import ca.palisadoes.starter.OutboxRelay;
import ca.palisadoes.starter.PoisonMessage;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.TopicBuilder;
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

    @Bean
    static NewTopic redemptions() {
        return TopicBuilder.name(LedgerService.REDEMPTIONS_TOPIC).partitions(6).build();
    }

    @Bean
    static NewTopic chainRedemptions() {
        return TopicBuilder.name("chain.redemptions").partitions(6).build();
    }

    @Bean
    static NewTopic deadLetters() {
        return TopicBuilder.name("chain.redemptions.dead").partitions(1).build();
    }
}
