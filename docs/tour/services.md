<a href="README.md"><img src="../art/tiles/services.svg" width="120" alt="Services. Opens the tour"></a>

# Services

Three Spring Boot services. Each owns one thing, and a starter holds what they share.

- **Payments** runs the process and asks the others to act
- **Ledger** owns accounts and bookings
- **Chain gateway** owns the signing key and talks to the blockchain

## Open it

- [Every module, and where to start reading](../../services)
- [How they fit together](../../docs/design.md)
- [What they share](../../services/starter/src/main/java/ca/palisadoes/starter/PlatformAutoConfiguration.java)

**Tested by** [LedgerIT](../../services/ledger-service/src/test/java/ca/palisadoes/ledger/LedgerIT.java)

---

[Back: The rules](rules.md) · [Front page](../../README.md) · [Next: Contracts](contracts.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
