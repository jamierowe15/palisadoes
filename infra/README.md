# <a href="../README.md"><img src="../docs/art/icon-cloud.svg" width="40" align="center" alt="Back to the main page"></a> Cloud

| Part | File |
|---|---|
| Hub and spoke network | [Terraform](azure/modules/network/main.tf), and again in [Bicep](bicep/network.bicep) |
| AKS, registry, virtual machine, load balancer | [compute.tf](azure/modules/platform/compute.tf) |
| Key Vault, workload identity, policies | [security.tf](azure/modules/platform/security.tf) |
| Service Bus, Event Grid, Event Hubs | [messaging.tf](azure/modules/platform/messaging.tf), [functions](../functions) |
| Logs, metrics, alerts | [observability.tf](azure/modules/platform/observability.tf) |
| Firewall, API Management, Front Door: planned, never built | [edge](azure/modules/edge/main.tf) |
| A small Google Cloud stack: checked, never deployed | [gcp](gcp/main.tf) |

[Set up Azure](../docs/azure.md), then start [the Azure workflow](../../../actions/workflows/azure.yml).

[← Back to the main page](../README.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
