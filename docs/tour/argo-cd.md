<a href="README.md"><img src="../art/tiles/argo-cd.svg" width="120" alt="Argo CD. Opens the tour"></a>

# Argo CD

Keeps the cluster equal to this repository.

- It installs the platform straight from Git
- A change made by hand is put back
- It may only touch one repository and one namespace

## Open it

- [The application](../../deploy/argocd/application.yaml)
- [The chart it installs](../../deploy/helm/palisadoes/values.yaml)
- [Every deployment file](../../deploy)

**Tested by** [The Kubernetes drills](../../scripts/kind-drills.sh)

---

[Back: Helm](helm.md) · [Front page](../../README.md) · [Next: Terraform](terraform.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
