# <a href="../../README.md"><img src="../../docs/art/icon-ledger.svg" width="40" align="center" alt="Back to the main page"></a> The rules

Plain Java 21 with no dependencies, so every rule can be read and tested without starting anything.

| Rule | File |
|---|---|
| Money is exact and never rounds quietly | [Money](src/main/java/ca/palisadoes/core/Money.java) |
| A booking that does not balance cannot exist | [JournalEntry](src/main/java/ca/palisadoes/core/JournalEntry.java) |
| After a mint, a payment can only go forward | [PaymentState](src/main/java/ca/palisadoes/core/PaymentState.java) |
| No gap and no duplicate in transaction numbers | [NonceManager](src/main/java/ca/palisadoes/core/NonceManager.java) |
| Editing one audit line breaks the chain | [AuditLog](src/main/java/ca/palisadoes/core/AuditLog.java) |
| Ledger, chain and statement must agree | [Reconciler](src/main/java/ca/palisadoes/core/Reconciler.java) |
| Bank messages are read safely | [Iso20022](src/main/java/ca/palisadoes/core/Iso20022.java) |
| Two people sign, and the key is never whole | [TwoPartySigner](src/main/java/ca/palisadoes/core/TwoPartySigner.java) |

The tests are in [PaymentRulesTest](src/test/java/ca/palisadoes/core/PaymentRulesTest.java) and [SigningTest](src/test/java/ca/palisadoes/core/SigningTest.java).

[← Back to the main page](../../README.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
