<a href="README.md"><img src="../art/tiles/terraform.svg" width="120" alt="Terraform. Opens the tour"></a>

# Terraform

Describes the Azure environment as code, in modules.

- Network, platform and edge are separate modules
- The edge module is a plan only and is never built
- The network is written a second time in Bicep, for comparison

## Open it

- [Start here](../../infra/azure/main.tf)
- [The network](../../infra/azure/modules/network/main.tf)
- [Identity, secrets and policies](../../infra/azure/modules/platform/security.tf)

**Tested by** [The infrastructure checks](../../.github/workflows/ci.yml)

---

[Back: Argo CD](argo-cd.md) · [Front page](../../README.md) · [Next: Azure](azure.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
