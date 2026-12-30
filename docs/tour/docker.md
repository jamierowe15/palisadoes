<a href="README.md"><img src="../art/tiles/docker.svg" width="120" alt="Docker. Opens the tour"></a>

# Docker

One file builds every image, from the same jars that were tested.

- The services run as an ordinary user, not as root
- Java's memory follows the limit of its container
- The whole platform starts on one machine with one script

## Open it

- [How the images are built](../../deploy/docker/Dockerfile)
- [The whole platform](../../docker-compose.yml)
- [The script that starts it](../../scripts/up.sh)

**Tested by** [The end-to-end test](../../scripts/e2e.py)

---

[Back: Rust](rust.md) · [Front page](../../README.md) · [Next: Kubernetes](kubernetes.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
