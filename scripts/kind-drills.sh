#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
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
fail() { echo "❌ $*" >&2; echo "| ❌ $1 | ${2:-} |" >> "$report"; kubectl -n "$ns" get pods -o wide >&2; kubectl -n "$ns" logs deployment/temporal --tail 30 >&2 || true; kubectl -n "$ns" logs -l 'app in (ledger-service,payments-service,chain-gateway)' --tail 60 --prefix >&2 || true; echo "== Why containers ended" >&2; endings >&2 || true; exit 1; }
endings() { # One line for each service container that ended: pod, reason, exit code
  kubectl -n "$ns" get pods -l 'app in (ledger-service,payments-service,chain-gateway)' -o json \
    | jq -r '.items[] | .metadata.name as $pod | .status.containerStatuses[]? | (.lastState.terminated, .state.terminated) | select(.) | "\($pod) \(.reason) \(.exitCode)"'
}
no_crash() { # A payment can survive a crash, so look for crashes too
  local ended; ended="$(endings)"
  [[ -z "$ended" ]] || fail "$1" "a service crashed: $(tr '\n' ' ' <<<"$ended")"
}
finish() {
  local code=$?
  jobs -p | xargs -r kill 2>/dev/null || true
  if [[ $code != 0 ]] && ! grep -q '❌' "$report"; then
    trap - EXIT
    fail "Unexpected stop" "the last step ended with code $code"
  fi
}
trap finish EXIT

echo "== Network"
kubectl apply --server-side -f https://raw.githubusercontent.com/projectcalico/calico/v3.33.1/manifests/calico.yaml >/dev/null
kubectl -n kube-system rollout status daemonset/calico-node --timeout=300s
kubectl wait --for=condition=ready node --all --timeout=120s
kubectl -n kube-system rollout status deployment/coredns --timeout=180s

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

install() { helm upgrade --install palisadoes deploy/helm/palisadoes --set registry="$registry" --set tag="$1" --set tokenAddress="$token_address" --set telemetry.enabled=false "${@:2}"; }
install lab --wait --timeout 6m || fail "Helm install"
pass "Helm install" "3 services ready"

api="$(scripts/token.sh "$run/jwt.pem" maker 'read write')"
# Calls come from a small pod inside the cluster, the way another service would make them. A tunnel from outside
# would break every time a drill kills the pod behind it.
kubectl run toolbox --image=curlimages/curl:8.10.1 --restart=Never --command -- sleep infinity
kubectl wait --for=condition=ready pod/toolbox --timeout=120s
call() { # Two limits: one for the service, and one for kubectl itself, whose connection can also hang.
  timeout -k 5 15 kubectl exec toolbox -- curl -sS --max-time 8 \
    -H "Authorization: Bearer $api" -H 'Content-Type: application/json' "$@"
}
wallet=0x1111111111111111111111111111111111111111
ledger=http://ledger-service:8081
payments=http://payments-service:8082
must() { # must <what> <curl arguments>: repeats for a minute, then stops with the server's own words. Repeats are safe.
  local what="$1" out="" end=$((SECONDS + 60)); shift
  while (( SECONDS < end )); do
    out="$(call --fail-with-body "$@" 2>&1)" && return
    echo "   $what, trying again: $(tail -1 <<<"$out")"
    sleep 2
  done
  fail "$what" "$(tail -3 <<<"${out:-no answer}" | tr '\n|' '  ')"
}
pay() { # pay <id> [command to run while it is in progress]
  local state="" reply="" end
  must "Open an account" -X PUT "$ledger/accounts/ACC-K8S" -d "{\"owner\":\"Nadia Brown\",\"wallet\":\"$wallet\",\"deposit\":100000}"
  must "Submit $1" -X POST "$payments/payments" -H "Idempotency-Key: $1" \
    -d "{\"account\":\"ACC-K8S\",\"customer\":\"Nadia Brown\",\"wallet\":\"$wallet\",\"amount\":500}"
  if [[ -n "${2:-}" ]]; then eval "$2"; fi
  end=$((SECONDS + 240))
  while (( SECONDS < end )); do
    reply="$(call "$payments/payments/$1" 2>&1 || true)"
    state="$(jq -r .state 2>/dev/null <<<"$reply" || true)"
    [[ "$state" == SETTLED ]] && return
    sleep 1
  done
  fail "Payment $1" "${state:-no state}. Last answer: $(tail -1 <<<"$reply" | tr '|' ' ')"
}
pay plain
no_crash "Payment on Kubernetes"
pass "Payment on Kubernetes" "settled, and no service crashed"

# The same call from another namespace must get no answer.
kubectl -n default run outsider --image=curlimages/curl:8.10.1 --restart=Never --command -- sleep infinity
kubectl -n default wait --for=condition=ready pod/outsider --timeout=120s
health="http://ledger-service.$ns.svc.cluster.local:8081/actuator/health/liveness"
must "Reach the ledger from its own namespace" "$health"
code=0
timeout -k 5 30 kubectl -n default exec outsider -- curl -s --max-time 5 -o /dev/null "$health" || code=$?
[[ $code == 28 ]] || fail "Network policy" "expected the call to time out (28), got $code"
pass "Network policy" "the ledger answers its own namespace and ignores the others"

pay podkill "kubectl delete pod -l app=payments-service --grace-period=0 --force >/dev/null 2>&1"
no_crash "Every payments pod killed mid-payment"
pass "Every payments pod killed mid-payment" "settled by the replacement pods"

kubectl rollout status deployment/payments-service --timeout=180s
undo=--atomic # Helm 4 renamed it
if helm upgrade --help | grep -q -- --rollback-on-failure; then undo=--rollback-on-failure; fi
if install does-not-exist "$undo" --timeout 60s 2>/dev/null; then fail "Bad release" "was accepted"; fi
kubectl rollout status deployment/ledger-service --timeout=180s
[[ "$(kubectl get deployment ledger-service -o jsonpath='{.spec.template.spec.containers[0].image}')" == "$registry/ledger-service:lab" ]] \
  || fail "Rollback"
pass "Broken release" "rolled back on its own, old pods kept serving"

kubectl wait --for=condition=failed job/heap-fixed --timeout=180s
kubectl wait --for=condition=complete job/heap-follows-limit --timeout=180s
reason="$(kubectl get pods -l job-name=heap-fixed -o jsonpath='{.items[0].status.containerStatuses[0].state.terminated.reason}')"
[[ "$reason" == OOMKilled ]] || fail "Heap drill" "$reason"
pass "Java heap and container limits" "-Xmx512m in 256 MB: OOMKilled. MaxRAMPercentage: $(kubectl logs job/heap-follows-limit)"

# GitOps. Needs a public repository, because Argo CD reads it like anyone else would. Ask with curl, not git: the
# checkout step leaves its login behind for git, so git can read a private repository that Argo CD cannot.
if [[ -n "${REPO_URL:-}" ]] && curl -sfo /dev/null "$REPO_URL"; then
  helm uninstall palisadoes --wait
  kubectl create namespace argocd
  kubectl apply -n argocd --server-side -f https://raw.githubusercontent.com/argoproj/argo-cd/v3.6.7/manifests/core-install.yaml >/dev/null
  kubectl -n argocd rollout status deployment/argocd-repo-server --timeout=300s
  sed -e "s#REPO_URL#$REPO_URL#" -e "s#REVISION#$REVISION#" -e "s#TOKEN_ADDRESS#$token_address#" deploy/argocd/application.yaml | kubectl apply -f -
  for _ in $(seq 120); do kubectl get deployment ledger-service >/dev/null 2>&1 && break; sleep 3; done
  kubectl rollout status deployment/ledger-service --timeout=300s \
    || fail "Argo CD" "$(kubectl -n argocd get application palisadoes -o jsonpath='{.status.conditions[*].message}' | tr '\n|' '  ')"
  kubectl scale deployment ledger-service --replicas=5
  for _ in $(seq 60); do [[ "$(kubectl get deployment ledger-service -o jsonpath='{.spec.replicas}')" == 2 ]] && break; sleep 3; done
  [[ "$(kubectl get deployment ledger-service -o jsonpath='{.spec.replicas}')" == 2 ]] || fail "Argo CD drift"
  pass "GitOps with Argo CD" "deployed from Git, and undid a change made by hand"
else
  echo "| ⏭️ GitOps with Argo CD | skipped: the repository is private |" >> "$report"
fi
