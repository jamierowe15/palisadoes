#!/usr/bin/env bash
# Installs the platform on a kind cluster and runs the Kubernetes drills. Expects a cluster, the three images as
# palisadoes/<service>:lab loaded into it, and contracts compiled. Usage: kind-drills.sh <report.md>
set -euo pipefail
cd "$(dirname "$0")/.."
report="$1"
run=.run
registry="${REGISTRY:-palisadoes}"
ns=palisadoes
mkdir -p "$run"
printf '| Drill | Result |\n|---|---|\n' > "$report"
pass() { echo "✅ $1: $2"; echo "| ✅ $1 | $2 |" >> "$report"; }
fail() { echo "❌ $*" >&2; echo "| ❌ $1 | ${2:-} |" >> "$report"; kubectl -n "$ns" get pods >&2; kubectl -n "$ns" logs -l 'app in (ledger-service,payments-service,chain-gateway)' --tail 60 --prefix >&2 || true; exit 1; }
trap 'jobs -p | xargs -r kill 2>/dev/null || true' EXIT

kubectl create namespace "$ns"
kubectl config set-context --current --namespace "$ns"
kubectl create configmap init-sql --from-file=deploy/docker/init.sql
kubectl apply -f deploy/kind/dependencies.yaml
for name in postgres kafka temporal anvil; do kubectl rollout status "deployment/$name" --timeout=300s; done

# Anvil's published first test key. Local chains only.
export DEPLOYER_KEY=0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80
export LOCAL_KEY=0x59c6995e998f97a5a0044966f0945389dc9e86dae88c7a8412f4603b6b78690d
kubectl port-forward service/anvil 8545:8545 >/dev/null & sleep 4
(cd contracts && npx hardhat run scripts/deploy.mjs && node scripts/grant.mjs 0x70997970C51812dc3A010C7d01b50e0d17dc79C8)
token_address="$(jq -r .token contracts/deployments/addresses.json)"

openssl genrsa -out "$run/jwt.pem" 2048 2>/dev/null
openssl rsa -in "$run/jwt.pem" -pubout -out "$run/jwt.pub.pem" 2>/dev/null
kubectl create secret generic palisadoes-secrets --from-file=JWT_PUBLIC_PEM="$run/jwt.pub.pem" \
  --from-literal=SERVICE_TOKEN="$(scripts/token.sh "$run/jwt.pem" platform 'read write')" --from-literal=LOCAL_KEY="$LOCAL_KEY"

install() { helm upgrade --install palisadoes deploy/helm/palisadoes --set registry="$registry" --set tag="$1" --set tokenAddress="$token_address" "${@:2}"; }
install lab --wait --timeout 6m || fail "Helm install"
pass "Helm install" "3 services ready"

api="$(scripts/token.sh "$run/jwt.pem" maker 'read write')"
forward() { kubectl port-forward "service/$1" "$2:$2" >/dev/null 2>&1 & echo $! ; }
call() { curl -s --retry 10 --retry-all-errors --retry-delay 1 -H "Authorization: Bearer $api" -H 'Content-Type: application/json' "$@"; }
wallet=0x1111111111111111111111111111111111111111
pay() {
  local ledger payments state=""
  ledger="$(forward ledger-service 8081)"; payments="$(forward payments-service 8082)"
  sleep 3
  call -X PUT localhost:8081/accounts/ACC-K8S -d "{\"owner\":\"Nadia Brown\",\"wallet\":\"$wallet\",\"deposit\":100000}" >/dev/null
  call -X POST localhost:8082/payments -H "Idempotency-Key: $1" -d "{\"account\":\"ACC-K8S\",\"customer\":\"Nadia Brown\",\"wallet\":\"$wallet\",\"amount\":500}" >/dev/null
  [[ -n "${2:-}" ]] && eval "$2"
  for _ in $(seq 120); do
    kill -0 "$payments" 2>/dev/null || payments="$(forward payments-service 8082)"
    state="$(call localhost:8082/payments/"$1" | jq -r .state 2>/dev/null || true)"
    [[ "$state" == SETTLED ]] && break
    sleep 1
  done
  kill "$ledger" "$payments" 2>/dev/null || true
  [[ "$state" == SETTLED ]] || fail "Payment $1" "$state"
}
pay plain
pass "Payment on Kubernetes" "settled"

pay podkill "kubectl delete pod -l app=payments-service --grace-period=0 --force >/dev/null 2>&1"
pass "Every payments pod killed mid-payment" "settled by the replacement pods"

kubectl rollout status deployment/payments-service --timeout=180s
if install does-not-exist --atomic --timeout 60s 2>/dev/null; then fail "Bad release" "was accepted"; fi
kubectl rollout status deployment/ledger-service --timeout=180s
[[ "$(kubectl get deployment ledger-service -o jsonpath='{.spec.template.spec.containers[0].image}')" == "$registry/ledger-service:lab" ]] \
  || fail "Rollback"
pass "Broken release" "rolled back on its own, old pods kept serving"

kubectl wait --for=condition=failed job/heap-fixed --timeout=180s
kubectl wait --for=condition=complete job/heap-follows-limit --timeout=180s
reason="$(kubectl get pods -l job-name=heap-fixed -o jsonpath='{.items[0].status.containerStatuses[0].state.terminated.reason}')"
[[ "$reason" == OOMKilled ]] || fail "Heap drill" "$reason"
pass "Java heap and container limits" "-Xmx512m in 256 MB: OOMKilled. MaxRAMPercentage: $(kubectl logs job/heap-follows-limit)"

# GitOps. Needs a public repository, because Argo CD reads it like anyone else would.
if [[ -n "${REPO_URL:-}" ]] && git ls-remote "$REPO_URL" >/dev/null 2>&1; then
  helm uninstall palisadoes --wait
  kubectl create namespace argocd
  kubectl apply -n argocd --server-side -f https://raw.githubusercontent.com/argoproj/argo-cd/v3.6.7/manifests/core-install.yaml >/dev/null
  kubectl -n argocd rollout status deployment/argocd-repo-server --timeout=300s
  sed -e "s#REPO_URL#$REPO_URL#" -e "s#REVISION#$REVISION#" -e "s#TOKEN_ADDRESS#$token_address#" deploy/argocd/application.yaml | kubectl apply -f -
  for _ in $(seq 120); do kubectl get deployment ledger-service >/dev/null 2>&1 && break; sleep 3; done
  kubectl rollout status deployment/ledger-service --timeout=300s || fail "Argo CD"
  kubectl scale deployment ledger-service --replicas=5
  for _ in $(seq 60); do [[ "$(kubectl get deployment ledger-service -o jsonpath='{.spec.replicas}')" == 2 ]] && break; sleep 3; done
  [[ "$(kubectl get deployment ledger-service -o jsonpath='{.spec.replicas}')" == 2 ]] || fail "Argo CD drift"
  pass "GitOps with Argo CD" "deployed from Git, and undid a change made by hand"
else
  echo "| ⏭️ GitOps with Argo CD | skipped: the repository is private |" >> "$report"
fi
