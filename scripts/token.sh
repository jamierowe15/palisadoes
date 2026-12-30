#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
# Prints a signed access token. Usage: token.sh <private-key.pem> <user> <scopes>
set -euo pipefail
b64() { openssl base64 -A | tr '+/' '-_' | tr -d '='; }
head="$(printf '{"alg":"RS256","typ":"JWT"}' | b64)"
body="$(printf '{"sub":"%s","scope":"%s","iat":%d,"exp":%d}' "$2" "$3" "$(date +%s)" "$(($(date +%s) + 14400))" | b64)"
printf '%s.%s.%s\n' "$head" "$body" "$(printf '%s.%s' "$head" "$body" | openssl dgst -sha256 -sign "$1" -binary | b64)"
