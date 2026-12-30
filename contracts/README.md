# <a href="../README.md"><img src="../docs/art/icon-chain.svg" width="40" align="center" alt="Back to the main page"></a> Smart contracts

| Contract | Standard | What it does |
|---|---|---|
| [DepositToken](src/DepositToken.sol) | ERC-20, EIP-2612, UUPS | One token is one cent. A payment reference mints once, ever |
| [DepositCertificate](src/DepositCertificate.sol) | ERC-721 | Locks tokens for a term. Whoever holds it at maturity is paid |
| [MultiCurrencyToken](src/MultiCurrencyToken.sol) | ERC-1155 | Many currencies in one contract |
| [CustomerAccount](src/CustomerAccount.sol) | ERC-4337 | A wallet with a daily limit, and a second key above it |
| [BankPaymaster](src/BankPaymaster.sol) | ERC-4337 | Pays the gas, within an allowance for each customer |
| [BatchDelegate](src/BatchDelegate.sol) | EIP-7702, EIP-712 | One signature, several payments |
| [DocumentAnchor](src/DocumentAnchor.sol) | | Proves a private document without showing it |

[Tests](test) cover ordinary use, fuzzing, invariants and attacks. [wallets.mjs](scripts/wallets.mjs) runs account abstraction live on a local chain. The [security review](../docs/security.md) lists what was found and fixed.

[← Back to the main page](../README.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
