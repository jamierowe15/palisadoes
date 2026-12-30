#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
# Starts the platform: makes throwaway keys, creates the four-validator network, deploys the contracts and
# gives the HSM key permission to mint. Needs Docker, Node 22 and the jars from "mvn package".
set -euo pipefail
cd "$(dirname "$0")/.."
run=.run
mkdir -p "$run/besu"

echo "== Keys"
openssl genrsa -out "$run/jwt.pem" 2048 2>/dev/null
openssl rsa -in "$run/jwt.pem" -pubout -out "$run/jwt.pub.pem" 2>/dev/null
(cd contracts && npm ci --silent)
read -r DEPLOYER_KEY deployer < <(cd contracts && node -e '
  const { Wallet } = require("ethers"); const w = Wallet.createRandom(); console.log(w.privateKey, w.address.slice(2))')
export DEPLOYER_KEY

echo "== Validators"
sed "s/DEPLOYER/$deployer/" deploy/docker/genesis-template.json > "$run/qbft.json"
docker run --rm --user 0 --entrypoint /opt/besu/bin/besu -v "$PWD/$run:/run/lab" hyperledger/besu:26.12.0 \
  operator generate-blockchain-config --config-file=/run/lab/qbft.json --to=/run/lab/generated --private-key-file-name=key
sudo chown -R "$(id -u)" "$run/generated"
cp "$run/generated/genesis.json" "$run/besu/"
n=0
for node in "$run"/generated/keys/*/; do
  n=$((n + 1))
  cp "$node/key" "$run/besu/node$n.key"
  [[ $n == 1 ]] && bootnode="enode://$(sed 's/^0x//' "$node/key.pub")@172.28.5.11:30303"
done
chmod -R a+rX "$run"

cat > .env <<ENV
BESU_OPTIONS=--genesis-file=/network/genesis.json --data-path=/opt/besu/data --rpc-http-enabled --rpc-http-api=ETH,NET,WEB3,QBFT,TXPOOL --host-allowlist=* --min-gas-price=0 --bootnodes=$bootnode
SERVICE_TOKEN=$(scripts/token.sh "$run/jwt.pem" platform "read write")
PKCS11_PIN=$(openssl rand -hex 4)
ENV

echo "== Images"
for service in ledger-service payments-service; do
  docker build -q -f deploy/docker/Dockerfile --target service --build-arg "SERVICE=$service" -t "palisadoes/$service" .
done
docker build -q -f deploy/docker/Dockerfile --target gateway -t palisadoes/chain-gateway .
docker build -q -f deploy/docker/Dockerfile --target hsm-setup -t palisadoes/hsm-setup .

echo "== Chain"
docker compose up -d besu1 besu2 besu3 besu4 postgres kafka mq temporal telemetry toxiproxy
block() { curl -sf -X POST -H 'content-type: application/json' localhost:8545 -d '{"jsonrpc":"2.0","id":1,"method":"eth_blockNumber","params":[]}' | jq -r '.result // "0x0"'; }
for _ in $(seq 90); do
  height="$(block || echo 0x0)"
  (( height >= 3 )) && break
  sleep 2
done
(( height >= 3 )) || { docker compose logs --tail 60 besu1 besu2; echo "The chain is not producing blocks" >&2; exit 1; }

echo "== Contracts"
(cd contracts && npx hardhat run scripts/deploy.mjs)
echo "TOKEN_ADDRESS=$(jq -r .token contracts/deployments/addresses.json)" >> .env

echo "== Services"
docker compose up -d
token="$(scripts/token.sh "$run/jwt.pem" operator "read write")"
for port in 8081 8082 8083; do
  for _ in $(seq 90); do
    curl -sf "localhost:$port/actuator/health" >/dev/null && continue 2
    sleep 2
  done
  docker compose ps
  docker compose logs --tail 60 ledger payments gateway
  echo "== First errors"
  for service in ledger payments gateway; do
    docker compose logs --no-log-prefix "$service" | grep -m 6 -E 'APPLICATION FAILED|Description:|Caused by:|Error:|Exception' || true
  done
  echo "The service on port $port did not start" >&2
  exit 1
done
signer="$(curl -sf -H "Authorization: Bearer $token" localhost:8083/signer | jq -r .address)"
(cd contracts && node scripts/grant.mjs "$signer")
echo "Ready. Grafana: http://localhost:3000   Temporal: http://localhost:8233"
