<a href="README.md"><img src="../art/tiles/ibm-mq.svg" width="120" alt="IBM MQ. Opens the tour"></a>

# IBM MQ

Brings in payments from older bank systems, as ISO 20022 messages.

- If processing fails, the message goes back on the queue
- After three attempts it is set aside and the sender is told
- An unreadable message is set aside at once, so it blocks nobody

## Open it

- [Reading from the queue](../../services/payments-service/src/main/java/ca/palisadoes/payments/MqIntake.java)
- [Reading the message safely](../../services/core/src/main/java/ca/palisadoes/core/Iso20022.java)
- [When messages pile up](../../docs/runbook.md)

**Tested by** [MqIntakeIT](../../services/payments-service/src/test/java/ca/palisadoes/payments/MqIntakeIT.java)

---

[Back: Kafka](kafka.md) · [Front page](../../README.md) · [Next: PostgreSQL](postgresql.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
