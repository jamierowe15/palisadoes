<a href="README.md"><img src="../art/tiles/rules.svg" width="120" alt="The rules. Opens the tour"></a>

# The rules

The money rules, in plain Java with no libraries at all. They can be read and tested without starting anything.

- A booking that does not add up to zero cannot be created
- Money is whole cents, and refuses to round quietly
- Once tokens exist, a payment can only go forward

## Open it

- [All the rules, one by one](../../services/core)
- [A booking](../../services/core/src/main/java/ca/palisadoes/core/JournalEntry.java)
- [The states of a payment](../../services/core/src/main/java/ca/palisadoes/core/PaymentState.java)

**Tested by** [PaymentRulesTest](../../services/core/src/test/java/ca/palisadoes/core/PaymentRulesTest.java)

---

[Back: k6](k6.md) · [Front page](../../README.md) · [Next: Services](services.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
