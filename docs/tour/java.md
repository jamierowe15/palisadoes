<a href="README.md"><img src="../art/tiles/java.svg" width="120" alt="Java 21. Opens the tour"></a>

# Java 21

The language of the services and of the money rules.

- Records and sealed types make a wrong booking or state impossible to build
- Virtual threads serve many waiting callers cheaply
- The drills compare garbage collectors and locks with real numbers

## Open it

- [The states of a payment, as a sealed set](../../services/core/src/main/java/ca/palisadoes/core/PaymentState.java)
- [Transaction numbers without gaps](../../services/core/src/main/java/ca/palisadoes/core/NonceManager.java)
- [The Java drills](../../performance/JvmDrills.java)

**Tested by** [NonceManagerTest](../../services/core/src/test/java/ca/palisadoes/core/NonceManagerTest.java)

---

[Back: Security](security.md) · [Front page](../../README.md) · [Next: Spring Boot](spring-boot.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
