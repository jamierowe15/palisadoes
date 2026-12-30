// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.payments;

import ca.palisadoes.core.Iso20022;
import ca.palisadoes.payments.MintWorkflow.Request;
import jakarta.jms.JMSException;
import jakarta.jms.TextMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jms.annotation.JmsListener;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.stereotype.Component;

/**
 * Takes pacs.008 payment messages from IBM MQ. The session is transacted: if this method throws, MQ puts the
 * message back and counts the attempt. After three attempts, or at once if it can never work, the message moves
 * to the backout queue and the sender is told.
 *
 * <p>The creditor account of the message is the customer's wallet address.
 */
@Component
@ConditionalOnProperty("palisadoes.mq.enabled")
class MqIntake {

    static final String IN = "DEV.QUEUE.1";
    static final String BACKOUT = "DEV.QUEUE.2";
    static final String STATUS = "DEV.QUEUE.3";
    private static final int MAX_ATTEMPTS = 3;
    private static final Logger LOG = LoggerFactory.getLogger(MqIntake.class);

    private final Payments payments;
    private final JmsTemplate jms;

    MqIntake(Payments payments, JmsTemplate jms) {
        this.payments = payments;
        this.jms = jms;
        // Sends join the listener's transaction, so the reply and the read succeed or fail together.
        this.jms.setSessionTransacted(true);
    }

    @JmsListener(destination = IN)
    public void receive(TextMessage message) throws JMSException {
        String xml = message.getText();
        Iso20022.CreditTransfer transfer;
        try {
            transfer = Iso20022.parsePacs008(xml);
            if (!transfer.creditorAccount().matches("0x[0-9a-fA-F]{40}")) {
                throw new Iso20022.InvalidMessage("Creditor account is not a wallet", null);
            }
        } catch (Iso20022.InvalidMessage e) {
            LOG.warn("Message moved to {}: {}", BACKOUT, e.getMessage());
            jms.convertAndSend(BACKOUT, xml);
            return;
        }
        if (message.getIntProperty("JMSXDeliveryCount") > MAX_ATTEMPTS) {
            jms.convertAndSend(BACKOUT, xml);
            jms.convertAndSend(STATUS, Iso20022.pacs002(transfer.messageId(), transfer.endToEndId(), false, "Could not be processed"));
            return;
        }
        payments.submit(new Request(transfer.endToEndId(), transfer.debtorAccount(), transfer.debtorName(),
                transfer.creditorAccount(), transfer.amount().minor(), "mq"));
    }
}
