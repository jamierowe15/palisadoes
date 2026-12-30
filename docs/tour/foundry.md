<a href="README.md"><img src="../art/tiles/foundry.svg" width="120" alt="Foundry. Opens the tour"></a>

# Foundry

Tests the contracts, including with random input.

- Fuzz tests try 512 random inputs each
- Invariant tests make long random sequences of calls, then check that the totals still add up
- An attacking contract tries to re-enter, and is stopped

## Open it

- [Settings](../../contracts/foundry.toml)
- [Token tests](../../contracts/test/Tokens.t.sol)
- [Wallet tests](../../contracts/test/Wallets.t.sol)

**Tested by** [Token tests](../../contracts/test/Tokens.t.sol)

---

[Back: OpenZeppelin](openzeppelin.md) · [Front page](../../README.md) · [Next: Hyperledger Besu](besu.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
