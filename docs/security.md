# <a href="README.md"><img src="art/icon-shield.svg" width="40" align="center" alt="All documents"></a> Security

## Threats and answers

| Threat | Answer | Proof |
|---|---|---|
| Signing key stolen from a server | The key is created in the HSM and cannot leave it | `SigningTest` |
| One dishonest employee | Large payments need a second person, and the first cannot approve | `e2e.py`: second person |
| Payment replayed | Refused by the workflow, the booking, the nonce and the contract | `e2e.py`: same payment again |
| Records altered afterwards | Each audit line is chained to the one before | `PaymentRulesTest` |
| Hostile XML message | External entities and document types are switched off | `PaymentRulesTest` |
| Stolen read token | Reading and writing need different scopes | `LedgerContractTest` |
| Changed build or dependency | Pinned actions, signed images, SBOM | release job |
| Cloud password leaked | There is none: GitHub, pods and functions sign in by identity | `azure.yml` |

## Contract review

A self-review, not an independent audit. Real money would need one.

| Finding | Severity | Result |
|---|---|---|
| A wallet could be created with one person holding both keys | Medium | Fixed: the constructor refuses it |
| The ERC-721 receive hook could re-enter `open` | Medium | Guarded, and called last. Test: `test_reentrantOpenIsBlocked` |
| The inherited `execute` would bypass the daily limit | High | Switched off. Test: `test_directCallsAreRefused` |
| One customer could use up the paymaster's deposit | Medium | A gas allowance for each account |
| `DEFAULT_ADMIN_ROLE` can grant every other role | Accepted | In production, give it to a multi-signature wallet with a delay |
| Block time can be moved by seconds | Accepted | Terms are measured in days |

## Controls

| Control | Where |
|---|---|
| Separation of duties | Contract roles: mint, burn, pause, freeze and upgrade are five different keys |
| Least privilege | OAuth scopes, Kubernetes security context, Azure RBAC |
| Traceability | Audit log, traces, Key Vault audit log |
| Resilience | Four validators, restart tests, restore drill |
| Change control | Pull request, tests, signed image, approval on the Azure environment |

---

[Back: Decisions](decisions.md) · [Front page](../README.md) · [Next: Runbook](runbook.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
