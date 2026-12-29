<p align="center"><a href="https://jamierowe15.github.io/palisadoes/"><img src="docs/art/banner.svg" alt="Palisadoes: a bank ledger, a blockchain, and one safe road between them" width="100%"></a></p>

<p align="center">
<a href="../../actions/workflows/ci.yml"><img src="../../actions/workflows/ci.yml/badge.svg" alt="Latest test run"></a>
<a href="LICENSE"><img src="https://img.shields.io/badge/licence-MIT-1d8a94" alt="MIT licence"></a>
<a href="docs/coverage.json"><img src="https://img.shields.io/badge/skills-58_mapped_to_tests-d8694f" alt="List of skills and where each is proven"></a>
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

## <a href="scripts/e2e.py"><img src="docs/art/icon-storm.svg" width="38" align="center" alt="The end-to-end test"></a> What the tests do to it

Every push builds the platform on GitHub's machines and then tries to break it. Each link opens the test that does it.

| | Attack | What must happen |
|:-:|---|---|
| 📨 | [The same payment sent 1,000 times at once](services/ledger-service/src/test/java/ca/palisadoes/ledger/LedgerIT.java) | One booking |
| 💥 | [The payments service killed halfway](scripts/e2e.py) | The payment finishes after the restart, once |
| ✍️ | [The gateway killed after signing](scripts/e2e.py) | No double mint |
| ✂️ | [The network to the chain cut](scripts/e2e.py) | Payments wait, then settle |
| 🗳️ | [Two of four validators stopped](scripts/e2e.py) | Nothing is finalized until one returns |
| ⏪ | [The chain rewrites its recent history](services/chain-gateway/src/test/java/ca/palisadoes/chain/ChainGatewayIT.java) | The event index unwinds and catches up |
| ☠️ | [A message that can never be read](services/payments-service/src/test/java/ca/palisadoes/payments/MqIntakeIT.java) | Set aside, and the queue keeps moving |
| 🔍 | [A wrong amount in the bank statement](services/core/src/main/java/ca/palisadoes/core/Reconciler.java) | Reconciliation names that one payment |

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

## <a href="docs/README.md"><img src="docs/art/icon-folder.svg" width="38" align="center" alt="All documents"></a> Find your way around

<table>
<tr>
<td width="25%" valign="top" align="center"><a href="services/core"><img src="docs/art/icon-ledger.svg" width="56" align="center" alt="The rules in plain Java"></a><br><br><b><a href="services/core">The rules</a></b><br>Money, double entry, ISO 20022 and signing, in plain Java</td>
<td width="25%" valign="top" align="center"><a href="services"><img src="docs/art/icon-workflow.svg" width="56" align="center" alt="Services"></a><br><br><b><a href="services">Services</a></b><br>Three Spring Boot services and the starter they share</td>
<td width="25%" valign="top" align="center"><a href="contracts"><img src="docs/art/icon-chain.svg" width="56" align="center" alt="Smart contracts"></a><br><br><b><a href="contracts">Contracts</a></b><br>Tokens, a smart wallet and a paymaster in Solidity</td>
<td width="25%" valign="top" align="center"><a href="solana"><img src="docs/art/icon-wallet.svg" width="56" align="center" alt="Solana program"></a><br><br><b><a href="solana">Solana</a></b><br>The same rules in Rust, with Anchor and Token-2022</td>
</tr>
<tr>
<td valign="top" align="center"><a href="performance"><img src="docs/art/icon-speed.svg" width="56" align="center" alt="Performance drills"></a><br><br><b><a href="performance">Performance</a></b><br>Planted faults, measured before and after the fix</td>
<td valign="top" align="center"><a href="deploy"><img src="docs/art/icon-play.svg" width="56" align="center" alt="Deployment"></a><br><br><b><a href="deploy">Deployment</a></b><br>Docker, Helm, Argo CD and a Kubernetes lab</td>
<td valign="top" align="center"><a href="infra"><img src="docs/art/icon-cloud.svg" width="56" align="center" alt="Cloud infrastructure"></a><br><br><b><a href="infra">Cloud</a></b><br>Azure in Terraform and Bicep, with three Functions</td>
<td valign="top" align="center"><a href="docs/security.md"><img src="docs/art/icon-shield.svg" width="56" align="center" alt="Security review"></a><br><br><b><a href="docs/security.md">Security</a></b><br>Threats, controls and a review of the contracts</td>
</tr>
</table>

<p><a href="#top"><img src="docs/art/divider.svg" width="100%" alt="Back to the top"></a></p>

## <a href="docs/coverage.json"><img src="docs/art/icon-messages.svg" width="38" align="center" alt="Skills and proofs"></a> Built with

Each badge opens the place where that tool is used.

**Services**<br>
<a href="services/core"><img src="https://img.shields.io/badge/Java_21-e76f00?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 21"></a>
<a href="services/starter"><img src="https://img.shields.io/badge/Spring_Boot-6db33f?style=for-the-badge&logo=springboot&logoColor=white" alt="Spring Boot"></a>
<a href="services/payments-service/src/main/java/ca/palisadoes/payments/MintWorkflowImpl.java"><img src="https://img.shields.io/badge/Temporal-141414?style=for-the-badge&logo=temporal&logoColor=white" alt="Temporal"></a>
<a href="services/starter/src/main/java/ca/palisadoes/starter/OutboxRelay.java"><img src="https://img.shields.io/badge/Kafka-231f20?style=for-the-badge&logo=apachekafka&logoColor=white" alt="Kafka"></a>
<a href="services/payments-service/src/main/java/ca/palisadoes/payments/MqIntake.java"><img src="https://img.shields.io/badge/IBM_MQ-0f62fe?style=for-the-badge&logo=&logoColor=white" alt="IBM MQ"></a>
<a href="services/ledger-service/src/main/resources/db/migration/V1__ledger.sql"><img src="https://img.shields.io/badge/PostgreSQL-4169e1?style=for-the-badge&logo=postgresql&logoColor=white" alt="PostgreSQL"></a>

**Blockchain**<br>
<a href="contracts/src"><img src="https://img.shields.io/badge/Solidity-363636?style=for-the-badge&logo=solidity&logoColor=white" alt="Solidity"></a>
<a href="contracts/src/DepositToken.sol"><img src="https://img.shields.io/badge/OpenZeppelin-4e5ee4?style=for-the-badge&logo=openzeppelin&logoColor=white" alt="OpenZeppelin"></a>
<a href="contracts/test"><img src="https://img.shields.io/badge/Foundry-8f3b45?style=for-the-badge&logo=&logoColor=white" alt="Foundry"></a>
<a href="docker-compose.yml"><img src="https://img.shields.io/badge/Hyperledger_Besu-2f3134?style=for-the-badge&logo=&logoColor=white" alt="Hyperledger Besu"></a>
<a href="services/chain-gateway/src/main/java/ca/palisadoes/chain/TransactionDesk.java"><img src="https://img.shields.io/badge/web3j-1d8a94?style=for-the-badge&logo=&logoColor=white" alt="web3j"></a>
<a href="contracts/scripts/wallets.mjs"><img src="https://img.shields.io/badge/ethers.js-2535a0?style=for-the-badge&logo=ethers&logoColor=white" alt="ethers.js"></a>
<a href="solana/src/lib.rs"><img src="https://img.shields.io/badge/Solana-9945ff?style=for-the-badge&logo=solana&logoColor=white" alt="Solana"></a>
<a href="solana"><img src="https://img.shields.io/badge/Rust-000000?style=for-the-badge&logo=rust&logoColor=white" alt="Rust"></a>

**Platform**<br>
<a href="deploy/docker/Dockerfile"><img src="https://img.shields.io/badge/Docker-2496ed?style=for-the-badge&logo=docker&logoColor=white" alt="Docker"></a>
<a href="deploy/kind/dependencies.yaml"><img src="https://img.shields.io/badge/Kubernetes-326ce5?style=for-the-badge&logo=kubernetes&logoColor=white" alt="Kubernetes"></a>
<a href="deploy/helm/palisadoes/templates/services.yaml"><img src="https://img.shields.io/badge/Helm-0f1689?style=for-the-badge&logo=helm&logoColor=white" alt="Helm"></a>
<a href="deploy/argocd/application.yaml"><img src="https://img.shields.io/badge/Argo_CD-ef7b4d?style=for-the-badge&logo=argo&logoColor=white" alt="Argo CD"></a>
<a href="infra/azure/main.tf"><img src="https://img.shields.io/badge/Terraform-844fba?style=for-the-badge&logo=terraform&logoColor=white" alt="Terraform"></a>
<a href="docs/azure.md"><img src="https://img.shields.io/badge/Azure-0078d4?style=for-the-badge&logo=&logoColor=white" alt="Azure"></a>
<a href=".github/workflows/ci.yml"><img src="https://img.shields.io/badge/GitHub_Actions-2088ff?style=for-the-badge&logo=githubactions&logoColor=white" alt="GitHub Actions"></a>
<a href="services/starter/src/main/resources/platform.yml"><img src="https://img.shields.io/badge/OpenTelemetry-425cc7?style=for-the-badge&logo=opentelemetry&logoColor=white" alt="OpenTelemetry"></a>
<a href="deploy/docker/dashboard.json"><img src="https://img.shields.io/badge/Grafana-f46800?style=for-the-badge&logo=grafana&logoColor=white" alt="Grafana"></a>
<a href="performance/load.js"><img src="https://img.shields.io/badge/k6-7d64ff?style=for-the-badge&logo=k6&logoColor=white" alt="k6"></a>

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

**Read more.** [Design](docs/design.md) · [Decisions](docs/decisions.md) · [Security](docs/security.md) ·
[Runbook](docs/runbook.md) · [Azure](docs/azure.md) · [Contributing](CONTRIBUTING.md)

<p align="center"><a href="#top"><img src="docs/art/icon-chain.svg" width="44" alt="Back to the top"></a><br><sub>Released under the <a href="LICENSE">MIT licence</a></sub></p>
