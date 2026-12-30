#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
# Creates a software HSM with a non-extractable secp256k1 key called "treasury".
# The key is generated inside the token. A throwaway certificate is stored beside it, because Java's PKCS#11
# key store only lists private keys that have one.
set -euo pipefail

dir="${1:?Usage: hsm-setup.sh <directory>}"
pin="${PKCS11_PIN:?Set PKCS11_PIN}"
mkdir -p "$dir/tokens"
dir="$(cd "$dir" && pwd)"
export SOFTHSM2_CONF="$dir/softhsm2.conf"
printf 'directories.tokendir = %s/tokens\nobjectstore.backend = file\n' "$dir" > "$SOFTHSM2_CONF"
module="$(find /usr/lib -name libsofthsm2.so -print -quit 2>/dev/null || true)"
[[ -n "$module" ]] || { echo "SoftHSM is not installed" >&2; exit 1; }

softhsm2-util --init-token --free --label palisadoes --pin "$pin" --so-pin "$pin" >/dev/null
p11() { pkcs11-tool --module "$module" --token-label palisadoes --login --pin "$pin" "$@"; }
p11 --keypairgen --key-type EC:secp256k1 --id 01 --label treasury >/dev/null

p11 --read-object --type pubkey --id 01 --output-file "$dir/treasury.pub.der" >/dev/null 2>&1
openssl ecparam -name secp256k1 -genkey -noout -out "$dir/throwaway.pem"
openssl req -new -x509 -key "$dir/throwaway.pem" -subj "/CN=throwaway" -out "$dir/issuer.pem"
openssl pkey -pubin -inform DER -in "$dir/treasury.pub.der" -out "$dir/treasury.pub.pem"
openssl req -new -key "$dir/throwaway.pem" -subj "/CN=treasury" -out "$dir/treasury.csr"
openssl x509 -req -in "$dir/treasury.csr" -force_pubkey "$dir/treasury.pub.pem" -CA "$dir/issuer.pem" \
  -CAkey "$dir/throwaway.pem" -set_serial 1 -days 3650 -outform DER -out "$dir/treasury.crt" 2>/dev/null
p11 --write-object "$dir/treasury.crt" --type cert --id 01 --label treasury >/dev/null

slot="$(softhsm2-util --show-slots | awk '/^Slot /{s=$2} /Label: +palisadoes/{print s; exit}')"
printf 'name = SoftHSM\nlibrary = %s\nslot = %s\n' "$module" "$slot" > "$dir/pkcs11.cfg"
echo "$dir/pkcs11.cfg"
