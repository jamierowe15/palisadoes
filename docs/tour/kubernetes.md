<a href="README.md"><img src="../art/tiles/kubernetes.svg" width="120" alt="Kubernetes. Opens the tour"></a>

# Kubernetes

A small cluster is built on every run, and then things are broken on purpose.

- Every payments pod is killed halfway through a payment, and it still settles
- The ledger ignores calls from outside its own namespace
- A service that crashes fails the test, even if the payment went through

## Open it

- [The cluster](../../deploy/kind/cluster.yaml)
- [What runs beside the services](../../deploy/kind/dependencies.yaml)
- [The deployment part of this project](../../docs/tour/deployment.md)

**Tested by** [The Kubernetes drills](../../scripts/kind-drills.sh)

---

[Back: Docker](docker.md) · [Front page](../../README.md) · [Next: Helm](helm.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
