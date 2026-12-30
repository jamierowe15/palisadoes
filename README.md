<p align="center"><a href="https://jamierowe15.github.io/palisadoes/"><img src="docs/art/banner.svg" alt="Palisadoes: a bank ledger, a blockchain, and one safe road between them" width="100%"></a></p>

<p align="center">
<a href="../../actions/workflows/ci.yml"><img src="../../actions/workflows/ci.yml/badge.svg" alt="Latest test run"></a>
<a href="LICENSE"><img src="https://img.shields.io/badge/licence-MIT-1d8a94" alt="MIT licence"></a>
<a href="docs/skills.md"><img src="https://img.shields.io/badge/skills-58_mapped_to_tests-d8694f" alt="List of skills and where each is proven"></a>
<a href="docs/decisions.md"><img src="https://img.shields.io/badge/decisions-written_down-5b4b94" alt="Decision record"></a>
</p>

<p align="center">
<a href="https://jamierowe15.github.io/palisadoes/"><img src="docs/art/button-site.svg" height="42" alt="Open the live site"></a>
<a href="https://jamierowe15.github.io/palisadoes/#break"><img src="docs/art/button-break.svg" height="42" alt="Break a payment"></a>
<a href="https://jamierowe15.github.io/palisadoes/#proof"><img src="docs/art/button-results.svg" height="42" alt="Latest results"></a>
<a href="docs/design.md"><img src="docs/art/button-design.svg" height="42" alt="Design"></a>
<a href="#run-it"><img src="docs/art/button-start.svg" height="42" alt="Run it"></a>
</p>

**Palisadoes turns a bank deposit into a digital token, moves it, and turns it back into money.** The hard part is not
the token. It is making sure that no crash, retry, network cut or duplicate message ever loses a cent or creates one.

The [Palisadoes](https://en.wikipedia.org/wiki/Palisadoes) is the strip of land that joins Kingston, Jamaica to Port
Royal. This project is the same kind of road, between a bank's ledger and a blockchain.

> [!NOTE]
> This is a learning project. Names, accounts and money are invented, and it has never handled a real payment.

<p><a href="#top"><img src="docs/art/divider.svg" width="100%" alt="Back to the top"></a></p>

## <a href="docs/attacks.md"><img src="docs/art/icon-storm.svg" width="38" align="center" alt="What the tests do to it"></a> What the tests do to it

Every push builds the platform on GitHub's machines and then tries to break it. Each link explains the attack
and opens its test.

| | Attack | What must happen |
|:-:|---|---|
| 📨 | [The same payment sent 1,000 times at once](docs/attacks.md#same-payment) | One booking |
| 💥 | [The payments service killed halfway](docs/attacks.md#payments-killed) | The payment finishes after the restart, once |
| ✍️ | [The gateway killed after signing](docs/attacks.md#gateway-killed) | No double mint |
| ✂️ | [The network to the chain cut](docs/attacks.md#network-cut) | Payments wait, then settle |
| 🗳️ | [Two of four validators stopped](docs/attacks.md#validators-stopped) | Nothing is finalized until one returns |
| ⏪ | [The chain rewrites its recent history](docs/attacks.md#history-rewritten) | The event index unwinds and catches up |
| ☠️ | [A message that can never be read](docs/attacks.md#unreadable-message) | Set aside, and the queue keeps moving |
| 🔍 | [A wrong amount in the bank statement](docs/attacks.md#wrong-amount) | Reconciliation names that one payment |

<p><a href="#top"><img src="docs/art/divider.svg" width="100%" alt="Back to the top"></a></p>

## <a href="docs/design.md"><img src="docs/art/icon-chain.svg" width="38" align="center" alt="The design document"></a> How it fits together

<a href="docs/design.md"><img src="docs/art/architecture.svg" alt="Architecture diagram. Opens the design document" width="100%"></a>

<details>
<summary><b>Follow one payment, step by step</b></summary>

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

</details>

<p><a href="#top"><img src="docs/art/divider.svg" width="100%" alt="Back to the top"></a></p>

## <a href="docs/tour/README.md"><img src="docs/art/icon-folder.svg" width="38" align="center" alt="The tour"></a> Find your way around

Pick a tile. Each opens a short page with the links that matter.

<table>
<tr>
<td width="25%" valign="top" align="center"><a href="docs/tour/rules.md"><img src="docs/art/tiles/rules.svg" width="112" alt="The rules"></a><br><br>Money, double entry, ISO 20022 and signing, in plain Java</td>
<td width="25%" valign="top" align="center"><a href="docs/tour/services.md"><img src="docs/art/tiles/services.svg" width="112" alt="Services"></a><br><br>Three Spring Boot services and the starter they share</td>
<td width="25%" valign="top" align="center"><a href="docs/tour/contracts.md"><img src="docs/art/tiles/contracts.svg" width="112" alt="Contracts"></a><br><br>Tokens, a smart wallet and a paymaster in Solidity</td>
<td width="25%" valign="top" align="center"><a href="docs/tour/solana.md"><img src="docs/art/tiles/solana.svg" width="112" alt="Solana"></a><br><br>The same rules in Rust, with Anchor and Token-2022</td>
</tr>
<tr>
<td width="25%" valign="top" align="center"><a href="docs/tour/performance.md"><img src="docs/art/tiles/performance.svg" width="112" alt="Performance"></a><br><br>Planted faults, measured before and after the fix</td>
<td width="25%" valign="top" align="center"><a href="docs/tour/deployment.md"><img src="docs/art/tiles/deployment.svg" width="112" alt="Deployment"></a><br><br>Docker, Helm, Argo CD and a Kubernetes lab</td>
<td width="25%" valign="top" align="center"><a href="docs/tour/cloud.md"><img src="docs/art/tiles/cloud.svg" width="112" alt="Cloud"></a><br><br>Azure in Terraform and Bicep, with three Functions</td>
<td width="25%" valign="top" align="center"><a href="docs/tour/security.md"><img src="docs/art/tiles/security.svg" width="112" alt="Security"></a><br><br>Threats, controls and a review of the contracts</td>
</tr>
</table>

<p><a href="#top"><img src="docs/art/divider.svg" width="100%" alt="Back to the top"></a></p>

## <a href="docs/skills.md"><img src="docs/art/icon-messages.svg" width="38" align="center" alt="Every skill and its proof"></a> Built with

Each badge says what that tool does here, and where to see it.

**Services**<br>
<a href="docs/tour/java.md"><img src="https://img.shields.io/badge/Java_21-e76f00?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 21"></a>
<a href="docs/tour/spring-boot.md"><img src="https://img.shields.io/badge/Spring_Boot-6db33f?style=for-the-badge&logo=springboot&logoColor=white" alt="Spring Boot"></a>
<a href="docs/tour/temporal.md"><img src="https://img.shields.io/badge/Temporal-141414?style=for-the-badge&logo=temporal&logoColor=white" alt="Temporal"></a>
<a href="docs/tour/kafka.md"><img src="https://img.shields.io/badge/Kafka-231f20?style=for-the-badge&logo=apachekafka&logoColor=white" alt="Kafka"></a>
<a href="docs/tour/ibm-mq.md"><img src="https://img.shields.io/badge/IBM_MQ-0f62fe?style=for-the-badge&logo=&logoColor=white" alt="IBM MQ"></a>
<a href="docs/tour/postgresql.md"><img src="https://img.shields.io/badge/PostgreSQL-4169e1?style=for-the-badge&logo=postgresql&logoColor=white" alt="PostgreSQL"></a>

**Blockchain**<br>
<a href="docs/tour/solidity.md"><img src="https://img.shields.io/badge/Solidity-363636?style=for-the-badge&logo=solidity&logoColor=white" alt="Solidity"></a>
<a href="docs/tour/openzeppelin.md"><img src="https://img.shields.io/badge/OpenZeppelin-4e5ee4?style=for-the-badge&logo=openzeppelin&logoColor=white" alt="OpenZeppelin"></a>
<a href="docs/tour/foundry.md"><img src="https://img.shields.io/badge/Foundry-8f3b45?style=for-the-badge&logo=&logoColor=white" alt="Foundry"></a>
<a href="docs/tour/besu.md"><img src="https://img.shields.io/badge/Hyperledger_Besu-2f3134?style=for-the-badge&logo=&logoColor=white" alt="Hyperledger Besu"></a>
<a href="docs/tour/web3j.md"><img src="https://img.shields.io/badge/web3j-1d8a94?style=for-the-badge&logo=&logoColor=white" alt="web3j"></a>
<a href="docs/tour/ethers.md"><img src="https://img.shields.io/badge/ethers.js-2535a0?style=for-the-badge&logo=ethers&logoColor=white" alt="ethers.js"></a>
<a href="docs/tour/solana.md"><img src="https://img.shields.io/badge/Solana-9945ff?style=for-the-badge&logo=solana&logoColor=white" alt="Solana"></a>
<a href="docs/tour/rust.md"><img src="https://img.shields.io/badge/Rust-000000?style=for-the-badge&logo=rust&logoColor=white" alt="Rust"></a>

**Platform**<br>
<a href="docs/tour/docker.md"><img src="https://img.shields.io/badge/Docker-2496ed?style=for-the-badge&logo=docker&logoColor=white" alt="Docker"></a>
<a href="docs/tour/kubernetes.md"><img src="https://img.shields.io/badge/Kubernetes-326ce5?style=for-the-badge&logo=kubernetes&logoColor=white" alt="Kubernetes"></a>
<a href="docs/tour/helm.md"><img src="https://img.shields.io/badge/Helm-0f1689?style=for-the-badge&logo=helm&logoColor=white" alt="Helm"></a>
<a href="docs/tour/argo-cd.md"><img src="https://img.shields.io/badge/Argo_CD-ef7b4d?style=for-the-badge&logo=argo&logoColor=white" alt="Argo CD"></a>
<a href="docs/tour/terraform.md"><img src="https://img.shields.io/badge/Terraform-844fba?style=for-the-badge&logo=terraform&logoColor=white" alt="Terraform"></a>
<a href="docs/tour/azure.md"><img src="https://img.shields.io/badge/Azure-0078d4?style=for-the-badge&logo=&logoColor=white" alt="Azure"></a>
<a href="docs/tour/github-actions.md"><img src="https://img.shields.io/badge/GitHub_Actions-2088ff?style=for-the-badge&logo=githubactions&logoColor=white" alt="GitHub Actions"></a>
<a href="docs/tour/opentelemetry.md"><img src="https://img.shields.io/badge/OpenTelemetry-425cc7?style=for-the-badge&logo=opentelemetry&logoColor=white" alt="OpenTelemetry"></a>
<a href="docs/tour/grafana.md"><img src="https://img.shields.io/badge/Grafana-f46800?style=for-the-badge&logo=grafana&logoColor=white" alt="Grafana"></a>
<a href="docs/tour/k6.md"><img src="https://img.shields.io/badge/k6-7d64ff?style=for-the-badge&logo=k6&logoColor=white" alt="k6"></a>

<p><a href="#top"><img src="docs/art/divider.svg" width="100%" alt="Back to the top"></a></p>

<a name="run-it"></a>

## <a href="../../actions/workflows/ci.yml"><img src="docs/art/icon-play.svg" width="38" align="center" alt="Open the workflow"></a> Run it

**On GitHub, with nothing to install:** open [the workflow](../../actions/workflows/ci.yml) and press **Run workflow**.
When it ends, its summary page is a scoreboard, and a row is green only if its test really ran and passed.

<details>
<summary><b>On a Linux machine</b> with Docker, Java 21, Node 22 and Foundry</summary>

```bash
(cd contracts && npm ci && git clone --depth 1 --branch v1.9.7 https://github.com/foundry-rs/forge-std lib/forge-std && forge build)
mvn -f services/pom.xml -DskipTests -DskipITs package
scripts/up.sh && python3 scripts/e2e.py
```

</details>

<details>
<summary><b>On Azure</b>, built, tested and removed in one run</summary>

It uses a little credit each time, so it only starts by hand. [Set it up once](docs/azure.md), then open
[the Azure workflow](../../actions/workflows/azure.yml).

</details>

<p><a href="#top"><img src="docs/art/divider.svg" width="100%" alt="Back to the top"></a></p>

## <a href="docs/README.md"><img src="docs/art/icon-info.svg" width="38" align="center" alt="All documents"></a> Good to know

**What is a stand-in.** The hardware security module is SoftHSM: the same PKCS#11 interface, but software. The
[two-party signer](services/core/src/main/java/ca/palisadoes/core/TwoPartySigner.java) shows how MPC works, without the
proofs that stop a cheating partner. Payment rails and the sanctions list are modelled.

**Read more.** [The tour](docs/tour/README.md) · [Attacks](docs/attacks.md) · [Skills](docs/skills.md) · [Design](docs/design.md) · [Decisions](docs/decisions.md) ·
[Security](docs/security.md) · [Runbook](docs/runbook.md) · [Azure](docs/azure.md) · [Contributing](CONTRIBUTING.md)

<p align="center"><a href="#top"><img src="docs/art/icon-chain.svg" width="44" alt="Back to the top"></a><br><sub>Released under the <a href="LICENSE">MIT licence</a></sub></p>

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
