<a href="README.md"><img src="../art/tiles/web3j.svg" width="120" alt="web3j. Opens the tour"></a>

# web3j

How the Java gateway signs and sends blockchain transactions.

- The signed transaction is saved before it is sent, so a crash loses nothing
- A stuck transaction is replaced with a higher fee, and still mints once
- If the chain rewrites its history, the event index follows

## Open it

- [Sending and following transactions](../../services/chain-gateway/src/main/java/ca/palisadoes/chain/TransactionDesk.java)
- [Reading events](../../services/chain-gateway/src/main/java/ca/palisadoes/chain/EventIndexer.java)
- [The gateway's API](../../services/chain-gateway/src/main/java/ca/palisadoes/chain/ChainController.java)

**Tested by** [ChainGatewayIT](../../services/chain-gateway/src/test/java/ca/palisadoes/chain/ChainGatewayIT.java)

---

[Back: Hyperledger Besu](besu.md) · [Front page](../../README.md) · [Next: ethers.js](ethers.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
