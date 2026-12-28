<p align="center"><img src="docs/banner.svg" alt="Palisadoes" width="100%"></p>

<p align="center">
  <a href="../../actions/workflows/ci.yml"><img src="../../actions/workflows/ci.yml/badge.svg" alt="Build status"></a>
  <img src="https://img.shields.io/badge/Java-21-e76f00" alt="Java 21">
  <img src="https://img.shields.io/badge/Spring_Boot-3.5-6db33f" alt="Spring Boot 3.5">
  <img src="https://img.shields.io/badge/Solidity-0.8-363636" alt="Solidity 0.8">
  <img src="https://img.shields.io/badge/Hyperledger_Besu-QBFT-2f3134" alt="Hyperledger Besu">
  <img src="https://img.shields.io/badge/Azure-Terraform-0078d4" alt="Azure with Terraform">
  <img src="https://img.shields.io/badge/licence-MIT-blue" alt="MIT licence">
</p>

Palisadoes turns a bank deposit into a digital token, moves it, and turns it back into money. The hard part is not
the token. It is making sure that no crash, retry, network cut or duplicate message ever loses a cent or creates one.

The [Palisadoes](https://en.wikipedia.org/wiki/Palisadoes) is the strip of land that joins Kingston, Jamaica to Port
Royal. This project is the same kind of road, between a bank's ledger and a blockchain.

> A learning project. Names, accounts and money are invented, and it has never handled a real payment.

## How a deposit becomes a token

```mermaid
sequenceDiagram
    autonumber
    actor C as Customer
    participant P as Payments (Temporal)
    participant L as Ledger (PostgreSQL)
    participant G as Chain gateway (HSM key)
    participant B as Besu, 4 validators
    C->>P: Pay, with an idempotency key (REST or IBM MQ)
    P->>P: Sanctions check, second approval if large
    P->>L: Hold the money
    P->>G: Mint the same amount
    G->>G: Sign and save, then send
    G->>B: Transaction
    B-->>G: Final
    P->>L: Settle
    Note over P,L: If the chain says no, the hold is released instead
```

Going back works without a coordinator: the ledger publishes a redemption event, the gateway burns the tokens and
answers with an event, and only then is the customer paid. If the payout fails, the tokens are minted back.

## What the tests do to it

Every push builds the platform on GitHub's machines and then tries to break it:

| Attack | What must happen |
|---|---|
| The same payment sent 1,000 times at once | One booking |
| The payments service killed halfway | The payment finishes after the restart, once |
| The gateway killed after signing | No double mint |
| The network to the chain cut | Payments wait, then settle |
| Two of four validators stopped | Nothing is finalized until one returns |
| The chain rewrites its recent history | The event index unwinds and catches up |
| A message that can never be read | Set aside, and the queue keeps moving |
| A wrong amount in the bank statement | Reconciliation names that one payment |

**[Open the latest run](../../actions/workflows/ci.yml)** and read its summary page: it is a scoreboard of
everything that was proven, and a row is green only if its test really ran.

## Find your way around

| Folder | What is in it |
|---|---|
| [`services/core`](services/core) | The rules, in plain Java with no libraries: money, double entry, ISO 20022, reconciliation, signing |
| [`services`](services) | Three Spring Boot services and the starter they share |
| [`contracts`](contracts) | Solidity: deposit token, certificate, multi-currency token, smart wallet, paymaster |
| [`solana`](solana) | The same deposit rules in Rust, with Anchor and Token-2022 |
| [`performance`](performance) | Planted faults, measured before and after the fix |
| [`deploy`](deploy) | Docker, Helm, Argo CD |
| [`infra`](infra) | Azure in Terraform and Bicep, and a small Google Cloud stack |
| [`functions`](functions) | Azure Functions for Service Bus, Event Grid and Event Hubs |
| [`docs`](docs) | [Design](docs/design.md), [decisions](docs/decisions.md), [security](docs/security.md), [runbook](docs/runbook.md), [Azure setup](docs/azure.md) |

## Run it

On GitHub: **Actions → Palisadoes → Run workflow**. Nothing is needed on your own computer.

On a Linux machine with Docker, Java 21, Node 22 and Foundry:

```bash
(cd contracts && npm ci && git clone --depth 1 --branch v1.9.7 https://github.com/foundry-rs/forge-std lib/forge-std && forge build)
mvn -f services/pom.xml -DskipTests -DskipITs package
scripts/up.sh && python3 scripts/e2e.py
```

## What is a stand-in

- The hardware security module is SoftHSM: the same PKCS#11 interface, but software.
- The two-party signer shows how MPC works. It leaves out the proofs that stop a cheating partner.
- Payment rails and the sanctions list are modelled. Real ones need a bank and a licence.
- The Azure workflow runs only when started by hand, because it costs money.

[MIT licence](LICENSE)
