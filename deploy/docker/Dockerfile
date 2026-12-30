# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
# One file, three images: docker build --build-arg SERVICE=ledger-service --target service .
# The jars are built and tested before this runs, so what is tested is what is shipped.
FROM eclipse-temurin:21-jre-noble AS base
RUN useradd --uid 10001 --no-create-home app
WORKDIR /app
# The heap follows the container's memory limit. A fixed -Xmx above the limit gets the process killed.
# ZGC lets the heap grow to its limit, and Java needs about as much again for code, threads and network buffers.
# With a bigger share, Kubernetes kills the service without a word in its log.
ENV MALLOC_ARENA_MAX=2
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=40 -XX:+UseZGC -XX:+ZGenerational -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "app.jar"]

FROM base AS service
ARG SERVICE
COPY services/${SERVICE}/target/${SERVICE}-1.0.0-app.jar app.jar
USER 10001

# The gateway also needs the software HSM library.
FROM base AS gateway
RUN apt-get update && apt-get install -y --no-install-recommends softhsm2 && rm -rf /var/lib/apt/lists/*
COPY services/chain-gateway/target/chain-gateway-1.0.0-app.jar app.jar
USER 10001

# Creates the key once, then exits. Kept apart so key tools are not in the running gateway.
FROM ubuntu:24.04 AS hsm-setup
RUN apt-get update && apt-get install -y --no-install-recommends softhsm2 opensc openssl && rm -rf /var/lib/apt/lists/*
RUN useradd --uid 10001 --no-create-home app && install -d -o app /hsm
COPY scripts/hsm-setup.sh /usr/local/bin/hsm-setup.sh
USER 10001
ENTRYPOINT ["bash", "-c", "test -f /hsm/pkcs11.cfg || hsm-setup.sh /hsm"]
