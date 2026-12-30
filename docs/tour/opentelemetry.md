<a href="README.md"><img src="../art/tiles/opentelemetry.svg" width="120" alt="OpenTelemetry. Opens the tour"></a>

# OpenTelemetry

Follows one payment through every service.

- Each service sends its traces and measurements to one place
- A single trace shows the payment and ledger services together
- The end-to-end test fails if that shared trace is missing

## Open it

- [The shared settings](../../services/starter/src/main/resources/platform.yml)
- [Where the data goes](../../docker-compose.yml)
- [The dashboard](../../docs/tour/grafana.md)

**Tested by** [The end-to-end test](../../scripts/e2e.py)

---

[Back: GitHub Actions](github-actions.md) · [Front page](../../README.md) · [Next: Grafana](grafana.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
