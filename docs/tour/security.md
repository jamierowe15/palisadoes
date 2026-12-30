<a href="README.md"><img src="../art/tiles/security.svg" width="120" alt="Security. Opens the tour"></a>

# Security

What could go wrong, what stops it, and which test proves it.

- The signing key stays inside a security module (a software one here)
- Large payments need a second person, who cannot be the one who asked
- Every run scans for known weaknesses and leaked secrets

## Open it

- [Threats, controls and the contract review](../../docs/security.md)
- [How the key is used without leaving the module](../../services/core/src/main/java/ca/palisadoes/core/HsmKey.java)
- [How to report a problem](../../.github/SECURITY.md)

**Tested by** [SigningTest](../../services/core/src/test/java/ca/palisadoes/core/SigningTest.java)

---

[Back: Cloud](cloud.md) · [Front page](../../README.md) · [Next: Java 21](java.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
