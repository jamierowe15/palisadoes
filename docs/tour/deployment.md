<a href="README.md"><img src="../art/tiles/deployment.svg" width="120" alt="Deployment. Opens the tour"></a>

# Deployment

How the platform is packed, started and updated, on one machine or on Kubernetes.

- The services run as an ordinary user, on read-only disks
- A broken release rolls back on its own while the old copies keep serving
- A change made by hand is undone by Argo CD

## Open it

- [Every deployment file](../../deploy)
- [The whole platform on one machine](../../docker-compose.yml)
- [The script that starts it](../../scripts/up.sh)

**Tested by** [The Kubernetes drills](../../scripts/kind-drills.sh)

---

[Back: Performance](performance.md) · [Front page](../../README.md) · [Next: Cloud](cloud.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
