<a href="README.md"><img src="../art/tiles/kafka.svg" width="120" alt="Kafka. Opens the tour"></a>

# Kafka

Carries events between the ledger and the chain gateway when tokens are turned back into money.

- Events are first saved with the booking, then sent, so neither can happen without the other
- A repeated event is recognised and ignored
- A message that can never work moves to a dead-letter topic

## Open it

- [Saving an event with the booking](../../services/starter/src/main/java/ca/palisadoes/starter/Outbox.java)
- [Sending it](../../services/starter/src/main/java/ca/palisadoes/starter/OutboxRelay.java)
- [Topics and retries](../../services/starter/src/main/java/ca/palisadoes/starter/PlatformAutoConfiguration.java)

**Tested by** [LedgerIT](../../services/ledger-service/src/test/java/ca/palisadoes/ledger/LedgerIT.java)

---

[Back: Temporal](temporal.md) · [Front page](../../README.md) · [Next: IBM MQ](ibm-mq.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
