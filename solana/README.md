# <a href="../README.md"><img src="../docs/art/icon-wallet.svg" width="40" align="center" alt="Back to the main page"></a> Solana

The deposit rules again, in Rust with Anchor and Token-2022. A payment reference can be used once, because its receipt is an account at an address made from the reference, and the same address cannot be created twice.

Read the [program](src/lib.rs), then the [tests](tests/deposit.rs), and run them with `cargo test`.

[← Back to the main page](../README.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
