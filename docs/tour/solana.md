<a href="README.md"><img src="../art/tiles/solana.svg" width="120" alt="Solana. Opens the tour"></a>

# Solana

The same deposit rules on a second blockchain, written in Rust with Anchor and Token-2022.

- Only the bank's key can mint
- A payment reference works once, because its receipt has a fixed address that cannot be created twice
- It runs in a test validator. It has never been put on a public network

## Open it

- [About this part](../../solana)
- [The program](../../solana/src/lib.rs)
- [Its settings and libraries](../../solana/Cargo.toml)

**Tested by** [Solana tests](../../solana/tests/deposit.rs)

---

[Back: Contracts](contracts.md) · [Front page](../../README.md) · [Next: Performance](performance.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
