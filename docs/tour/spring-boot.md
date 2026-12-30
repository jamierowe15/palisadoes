<a href="README.md"><img src="../art/tiles/spring-boot.svg" width="120" alt="Spring Boot. Opens the tour"></a>

# Spring Boot

The framework around the three services. A starter written here gives each of them the same security, errors and messaging.

- Reading and writing need different access scopes
- A booking and its event are saved in one transaction
- The audit line stays even when the booking is refused

## Open it

- [The shared starter](../../services/starter/src/main/java/ca/palisadoes/starter/PlatformAutoConfiguration.java)
- [Bookings](../../services/ledger-service/src/main/java/ca/palisadoes/ledger/Bookkeeper.java)
- [The audit trail](../../services/ledger-service/src/main/java/ca/palisadoes/ledger/AuditTrail.java)

**Tested by** [LedgerContractTest](../../services/ledger-service/src/test/java/ca/palisadoes/ledger/LedgerContractTest.java)

---

[Back: Java 21](java.md) · [Front page](../../README.md) · [Next: Temporal](temporal.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
