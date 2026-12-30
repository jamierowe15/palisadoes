<a href="README.md"><img src="../art/tiles/openzeppelin.svg" width="120" alt="OpenZeppelin. Opens the tour"></a>

# OpenZeppelin

Widely reviewed building blocks for tokens. Only the bank's own rules are written here.

- The standard token, permits, roles and pausing come from the library
- The upgrade needs its own role
- The rule that a payment reference mints once is added on top

## Open it

- [How the token uses it](../../contracts/src/DepositToken.sol)
- [The certificate](../../contracts/src/DepositCertificate.sol)
- [Why not write our own](../../docs/decisions.md)

**Tested by** [Token tests](../../contracts/test/Tokens.t.sol)

---

[Back: Solidity](solidity.md) · [Front page](../../README.md) · [Next: Foundry](foundry.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
