# <a href="../README.md"><img src="art/icon-storm.svg" width="40" align="center" alt="Back to the front page"></a> What the tests do to it

Every run builds the platform on GitHub's machines and then tries to break it.

[The same payment, 1,000 times at once](#same-payment) · [The payments service, killed halfway](#payments-killed) · [The gateway, killed after signing](#gateway-killed) · [The network to the chain, cut](#network-cut) · [Two of four validators, stopped](#validators-stopped) · [The chain rewrites its history](#history-rewritten) · [A message that can never be read](#unreadable-message) · [A wrong amount in the bank statement](#wrong-amount)

---

<a name="same-payment"></a>

## 📨 The same payment, 1,000 times at once

A nervous customer, a retrying phone or a slow network can send one payment again and again.

- **The attack:** 1,000 copies of one payment are sent to the ledger at the same moment.
- **What must happen:** Exactly one booking. The other 999 callers get the same answer.

[The test](../services/ledger-service/src/test/java/ca/palisadoes/ledger/LedgerIT.java) · [The code that stops it](../services/ledger-service/src/main/java/ca/palisadoes/ledger/Bookkeeper.java)

---

<a name="payments-killed"></a>

## 💥 The payments service, killed halfway

Servers crash at the worst moment.

- **The attack:** The chain is cut off so the payment is certainly half done. Then the service is killed and started again.
- **What must happen:** The payment finishes after the restart, once.

[The test](../scripts/e2e.py) · [The code that remembers](../services/payments-service/src/main/java/ca/palisadoes/payments/MintWorkflowImpl.java)

---

<a name="gateway-killed"></a>

## ✍️ The gateway, killed after signing

This is the most dangerous moment: the transaction is out, and nobody knows if it worked.

- **The attack:** Two validators are frozen so nothing can be confirmed. The gateway signs and sends, and is killed.
- **What must happen:** After the restart it recognises its own transaction. The tokens are created once.

[The test](../scripts/e2e.py) · [The code that saves before sending](../services/chain-gateway/src/main/java/ca/palisadoes/chain/TransactionDesk.java)

---

<a name="network-cut"></a>

## ✂️ The network to the chain, cut

Networks fail without warning.

- **The attack:** A proxy between the gateway and the chain is switched off.
- **What must happen:** The payment waits with the money safely held, then settles when the network returns.

[The test](../scripts/e2e.py) · [The circuit breaker](../services/payments-service/src/main/java/ca/palisadoes/payments/ServiceClient.java)

---

<a name="validators-stopped"></a>

## 🗳️ Two of four validators, stopped

A private blockchain needs more than two thirds of its validators.

- **The attack:** Two of the four are stopped, and a payment is sent.
- **What must happen:** Nothing is finalized until one returns. Then the payment settles.

[The test](../scripts/e2e.py) · [The four validators](../docker-compose.yml)

---

<a name="history-rewritten"></a>

## ⏪ The chain rewrites its history

Some blockchains can replace their latest blocks.

- **The attack:** A test chain is rolled back and given different blocks.
- **What must happen:** The event index unwinds the lost blocks and catches up with the new ones.

[The test](../services/chain-gateway/src/test/java/ca/palisadoes/chain/ChainGatewayIT.java) · [The event index](../services/chain-gateway/src/main/java/ca/palisadoes/chain/EventIndexer.java)

---

<a name="unreadable-message"></a>

## ☠️ A message that can never be read

One broken message can block everyone behind it.

- **The attack:** A damaged message is put on the IBM MQ queue, and another on a Kafka topic with a good one behind it.
- **What must happen:** The broken one is set aside at once, and the queue keeps moving.

[The IBM MQ test](../services/payments-service/src/test/java/ca/palisadoes/payments/MqIntakeIT.java) · [The Kafka test](../services/ledger-service/src/test/java/ca/palisadoes/ledger/LedgerIT.java) · [The code that reads the queue](../services/payments-service/src/main/java/ca/palisadoes/payments/MqIntake.java)

---

<a name="wrong-amount"></a>

## 🔍 A wrong amount in the bank statement

Books that disagree by one cent must not go unnoticed.

- **The attack:** One amount in the bank statement is changed by a single cent.
- **What must happen:** Reconciliation names that one payment, and no other.

[The test](../scripts/e2e.py) · [The code that compares](../services/core/src/main/java/ca/palisadoes/core/Reconciler.java)

---

[Front page](../README.md) · [The tour](tour/README.md) · [Every skill and its proof](skills.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
