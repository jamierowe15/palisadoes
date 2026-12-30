# <a href="README.md"><img src="art/icon-cloud.svg" width="40" align="center" alt="All documents"></a> Azure

The **Azure** workflow builds the environment, tests it and removes it in one run. It costs a little credit each time,
so it only starts by hand.

## Set up, once

1. Open [Azure Cloud Shell](https://shell.azure.com) and choose Bash.
2. Run this with your own repository name:

   ```bash
   curl -sO https://raw.githubusercontent.com/OWNER/palisadoes/main/scripts/azure-connect.sh
   bash azure-connect.sh OWNER/palisadoes
   ```

3. In GitHub, open **Settings → Secrets and variables → Actions → Variables** and add the three values it prints.
   They are names, not passwords.
4. **Actions → Azure → Run workflow.**

If your subscription only allows certain regions, add a variable `AZURE_LOCATION`, such as `eastus`.

## If a run is cancelled halfway

Look for a group called `rg-palisadoes-dev-...` in the portal and delete it. That stops all cost.

## What gets built

| Part | Details |
|---|---|
| Network | Hub and spoke, peering, security group, private DNS |
| Compute | AKS with workload identity, registry, one virtual machine behind an internal load balancer |
| Security | Key Vault with no public access, two policies that refuse unsafe storage |
| Messaging | Service Bus, Event Grid, Event Hubs, one function for each |
| Monitoring | Log Analytics, Application Insights, a dead-letter alert |
| Planned only | Azure Firewall, API Management, Front Door |

---

[Back: Runbook](runbook.md) · [Front page](../README.md) · [Next: Design](design.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
