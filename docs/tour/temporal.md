<a href="README.md"><img src="../art/tiles/temporal.svg" width="120" alt="Temporal. Opens the tour"></a>

# Temporal

Remembers how far each payment got, so a crash only pauses it.

- Hold, mint, wait and settle are separate steps, each safe to repeat
- If the chain says no, the held money is released
- A large payment can wait up to a day for a second person

## Open it

- [The payment process](../../services/payments-service/src/main/java/ca/palisadoes/payments/MintWorkflowImpl.java)
- [The steps it calls](../../services/payments-service/src/main/java/ca/palisadoes/payments/MintActivitiesImpl.java)
- [Why Temporal](../../docs/decisions.md)

**Tested by** [MintWorkflowTest](../../services/payments-service/src/test/java/ca/palisadoes/payments/MintWorkflowTest.java)

---

[Back: Spring Boot](spring-boot.md) · [Front page](../../README.md) · [Next: Kafka](kafka.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
