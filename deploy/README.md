# <a href="../README.md"><img src="../docs/art/icon-play.svg" width="40" align="center" alt="Back to the main page"></a> Deployment

| Part | File |
|---|---|
| Container images, run as an ordinary user | [Dockerfile](docker/Dockerfile) |
| The whole platform on one machine | [docker-compose.yml](../docker-compose.yml) |
| Helm chart: probes, disruption budgets, network policy, read-only disks | [services.yaml](helm/palisadoes/templates/services.yaml) |
| Kubernetes lab and heap drill | [cluster.yaml](kind/cluster.yaml), [dependencies.yaml](kind/dependencies.yaml), [kind-drills.sh](../scripts/kind-drills.sh) |
| Argo CD | [application.yaml](argocd/application.yaml) |
| Grafana dashboard | [dashboard.json](docker/dashboard.json) |

[← Back to the main page](../README.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
