<a href="README.md"><img src="../art/tiles/helm.svg" width="120" alt="Helm. Opens the tour"></a>

# Helm

Installs and updates the three services together.

- Health checks decide when a new copy may take traffic
- Network rules, disruption budgets and read-only disks are included
- A failed update is undone on its own

## Open it

- [The template](../../deploy/helm/palisadoes/templates/services.yaml)
- [The settings](../../deploy/helm/palisadoes/values.yaml)
- [Every deployment file](../../deploy)

**Tested by** [The Kubernetes drills](../../scripts/kind-drills.sh)

---

[Back: Kubernetes](kubernetes.md) · [Front page](../../README.md) · [Next: Argo CD](argo-cd.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
