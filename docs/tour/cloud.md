<a href="README.md"><img src="../art/tiles/cloud.svg" width="120" alt="Cloud. Opens the tour"></a>

# Cloud

An Azure environment described as code. The files are checked on every run. The full deployment has not been run yet.

- A hub-and-spoke network with private access to storage and secrets
- Workloads sign in by identity, so there is no password to steal
- Three small Functions for Service Bus, Event Grid and Event Hubs

## Open it

- [Every cloud file](../../infra)
- [Set it up in your own Azure account](../../docs/azure.md)
- [The Functions](../../functions)

**Tested by** [Function tests](../../functions/tests/test_rules.py)

---

[Back: Deployment](deployment.md) · [Front page](../../README.md) · [Next: Security](security.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
