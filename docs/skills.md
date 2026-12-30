# <a href="../README.md"><img src="art/icon-info.svg" width="40" align="center" alt="Back to the front page"></a> Every skill and its proof

58 skills, each linked to the file that shows it. The last column names the job that tests it in [the latest run](../../../actions/workflows/ci.yml).

[Java and the JVM](#java-and-the-jvm) · [Spring](#spring) · [Databases](#databases) · [Messaging](#messaging) · [Distributed systems](#distributed-systems) · [Blockchain](#blockchain) · [Custody](#custody) · [Payments](#payments) · [Platform](#platform) · [Azure](#azure) · [Design](#design)

## Java and the JVM

| Skill | Where to look | Tested in |
|---|---|---|
| Records, sealed types, pattern matching | [PaymentState, JournalEntry](../services/core/src/main/java/ca/palisadoes/core/PaymentState.java) | Java services |
| Virtual threads, pinning, ThreadLocal against ScopedValue | [JvmDrills: pinning, threadLocals](../performance/JvmDrills.java) | Performance drills |
| Structured concurrency (preview in Java 21) | [JvmDrills: structuredConcurrency](../performance/JvmDrills.java) | Performance drills |
| Lock contention, allocation, garbage collectors, JFR | [JvmDrills, before and after](../performance/JvmDrills.java) | Performance drills |
| Benchmarking streams and locks with JMH | [CoreBenchmarks](../services/benchmarks/src/main/java/ca/palisadoes/benchmarks/CoreBenchmarks.java) | Java services |
| JVM memory inside container limits | [kind-drills.sh: heap drill](../deploy/kind/dependencies.yaml) | Kubernetes |

## Spring

| Skill | Where to look | Tested in |
|---|---|---|
| Boot, Data JPA, validation, scheduling | [ledger-service](../services/ledger-service) | Java services |
| Transaction propagation: MANDATORY and REQUIRES_NEW through the proxy | [LedgerIT](../services/ledger-service/src/main/java/ca/palisadoes/ledger/AuditTrail.java) | Java services |
| Own auto-configuration | [starter](../services/starter/src/main/java/ca/palisadoes/starter/PlatformAutoConfiguration.java) | Java services |
| OAuth2 resource server, scopes, least privilege | [LedgerContractTest](../services/ledger-service/src/test/java/ca/palisadoes/ledger/LedgerContractTest.java) | Java services |

## Databases

| Skill | Where to look | Tested in |
|---|---|---|
| Double entry enforced in code and in PostgreSQL | [PaymentRulesTest, sql-drills.sh](../services/ledger-service/src/main/resources/db/migration/V1__ledger.sql) | Performance drills |
| Execution plans, indexes, deadlocks, write skew, isolation levels | [sql-drills.sh](../performance/sql-drills.sh) | Performance drills |
| Connection pool behaviour under 1,000 callers | [LedgerIT](../services/ledger-service/src/test/java/ca/palisadoes/ledger/LedgerIT.java) | Java services |
| Backup and restore | [e2e.py: disaster recovery](../scripts/e2e.py) | Whole platform |

## Messaging

| Skill | Where to look | Tested in |
|---|---|---|
| Kafka: keys and order, consumer groups, retries, dead letters | [LedgerIT](../services/ledger-service/src/test/java/ca/palisadoes/ledger/LedgerIT.java) | Java services |
| IBM MQ: transacted sessions, redelivery, backout queue | [MqIntakeIT](../services/payments-service/src/main/java/ca/palisadoes/payments/MqIntake.java) | Java services |
| Transactional outbox and inbox | [Outbox, OutboxRelay, LedgerIT](../services/starter/src/main/java/ca/palisadoes/starter/Outbox.java) | Java services |

## Distributed systems

| Skill | Where to look | Tested in |
|---|---|---|
| Idempotency: 1,000 copies, one booking | [LedgerIT](../services/ledger-service/src/main/java/ca/palisadoes/ledger/Bookkeeper.java) | Java services |
| Orchestrated saga with compensation | [MintWorkflowTest](../services/payments-service/src/main/java/ca/palisadoes/payments/MintWorkflowImpl.java) | Java services |
| Choreographed saga with compensation | [e2e.py: redemption](../services/chain-gateway/src/main/java/ca/palisadoes/chain/RedemptionRequests.java) | Whole platform |
| Durable execution: replay, heartbeats, versioning (Temporal) | [MintWorkflowTest, e2e.py: killed service](../services/payments-service/src/test/java/ca/palisadoes/payments/MintWorkflowTest.java) | Whole platform |
| Circuit breaker, bulkhead, timeouts | [ServiceClientTest](../services/payments-service/src/main/java/ca/palisadoes/payments/ServiceClient.java) | Java services |
| Network partition and process kill | [e2e.py with Toxiproxy](../scripts/e2e.py) | Whole platform |
| Consumer-driven API contract | [api-contracts, tested from both sides](../api-contracts/payments-to-ledger.json) | Java services |
| Load test with a latency limit | [k6, load.js](../performance/load.js) | Whole platform |

## Blockchain

| Skill | Where to look | Tested in |
|---|---|---|
| ERC-20, ERC-721, ERC-1155 with OpenZeppelin | [contracts/src](../contracts/src) | Smart contracts |
| Fuzz and invariant tests, reentrancy, access control, upgrades | [contracts/test, Foundry](../contracts/test/Tokens.t.sol) | Smart contracts |
| Static security analysis | [Slither, fails on medium](../docs/security.md) | Smart contracts |
| Hardhat deployment | [deploy.mjs](../contracts/scripts/deploy.mjs) | Whole platform |
| ERC-4337: smart account, bundler, paymaster | [Wallets.t.sol, wallets.mjs](../contracts/src/CustomerAccount.sol) | Smart contracts |
| EIP-7702 delegation and EIP-712 signatures | [Wallets.t.sol, wallets.mjs](../contracts/src/BatchDelegate.sol) | Smart contracts |
| Four-validator Hyperledger Besu network with QBFT | [e2e.py: validators stop](../docker-compose.yml) | Whole platform |
| web3j: nonces, gas, stuck transactions, crash recovery | [ChainGatewayIT](../services/chain-gateway/src/main/java/ca/palisadoes/chain/TransactionDesk.java) | Java services |
| Finality and chain reorganizations | [ChainGatewayIT](../services/chain-gateway/src/main/java/ca/palisadoes/chain/EventIndexer.java) | Java services |
| Private data kept off chain, only a hash on it | [DocumentAnchor](../contracts/src/DocumentAnchor.sol) | Smart contracts |
| Solana: Rust, Anchor, Token-2022 | [solana/](../solana/src/lib.rs) | Solana |

## Custody

| Skill | Where to look | Tested in |
|---|---|---|
| Signing key held in a (software) HSM through PKCS#11 | [SigningTest, live in e2e](../services/core/src/main/java/ca/palisadoes/core/HsmKey.java) | Whole platform |
| Two-party (MPC) signing, study version | [TwoPartySigner, SigningTest](../services/core/src/main/java/ca/palisadoes/core/TwoPartySigner.java) | Java services |
| Daily limits, two-key payments, maker-checker | [Wallets.t.sol, e2e.py](../contracts/src/CustomerAccount.sol) | Whole platform |

## Payments

| Skill | Where to look | Tested in |
|---|---|---|
| ISO 20022: pacs.008, pacs.002, camt.053 | [Iso20022, PaymentRulesTest](../services/core/src/main/java/ca/palisadoes/core/Iso20022.java) | Java services |
| Rails, cutoffs and settlement dates (modelled) | [PaymentRail](../services/core/src/main/java/ca/palisadoes/core/PaymentRail.java) | Java services |
| Three-way reconciliation | [e2e.py: finds the planted error](../services/core/src/main/java/ca/palisadoes/core/Reconciler.java) | Whole platform |
| Sanctions screening (invented names) | [SanctionsScreen, e2e.py](../services/core/src/main/java/ca/palisadoes/core/SanctionsScreen.java) | Whole platform |
| Tamper-evident audit log | [AuditLog, e2e.py](../services/core/src/main/java/ca/palisadoes/core/AuditLog.java) | Whole platform |

## Platform

| Skill | Where to look | Tested in |
|---|---|---|
| Docker, Helm, Kubernetes, network policy | [deploy/, kind-drills.sh](../deploy) | Kubernetes |
| Failed release rolls back on its own | [kind-drills.sh](../scripts/kind-drills.sh) | Kubernetes |
| GitOps with Argo CD, drift undone | [kind-drills.sh](../deploy/argocd/application.yaml) | Kubernetes |
| Metrics and traces across services: OpenTelemetry, Grafana | [e2e.py: tracing](../deploy/docker/dashboard.json) | Whole platform |
| Image signing, SBOM, provenance | [release job](../.github/workflows/ci.yml) | Signed images |
| Dependency, secret and configuration scanning | [security job](../.github/workflows/ci.yml) | Scan |

## Azure

| Skill | Where to look | Tested in |
|---|---|---|
| Terraform modules, Bicep and ARM, validated | [infra/](../infra) | Infrastructure code |
| Functions for Service Bus, Event Grid and Event Hubs | [functions/](../functions) | Infrastructure code |
| AKS, ACR, private endpoints, NSGs, load balancer, VM | [azure.yml](../infra/azure/modules/platform/compute.tf) | ☁️ Azure run |
| Entra workload identity, RBAC, Key Vault, Azure Policy | [azure.yml](../infra/azure/modules/platform/security.tf) | ☁️ Azure run |
| Azure Monitor, Log Analytics, Application Insights | [azure.yml](../infra/azure/modules/platform/observability.tf) | ☁️ Azure run |
| Firewall, API Management, Front Door: planned, not built | [infra/azure/modules/edge](../infra/azure/modules/edge/main.tf) | ☁️ Azure run |
| The same build in Jenkins and Azure DevOps | [Jenkinsfile, azure-pipelines.yml](../Jenkinsfile) | 📄 Written |

## Design

| Skill | Where to look | Tested in |
|---|---|---|
| Architecture, decisions, threat model, runbook, security review | [docs/](../docs) | 📄 Written |

☁️ is tested only by the separate Azure workflow, which has not been run yet. 📄 is written work, not something a test can prove.

---

[Front page](../README.md) · [The tour](tour/README.md) · [What the tests do to it](attacks.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
