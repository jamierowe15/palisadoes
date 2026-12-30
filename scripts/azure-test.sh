#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
# Checks the deployed Azure environment from the outside. Usage: azure-test.sh <report.md>
set -euo pipefail
cd "$(dirname "$0")/.."
report="$1"
names="$(terraform -chdir=infra/azure output -json platform)"
group="$(terraform -chdir=infra/azure output -raw resource_group)"
n() { jq -r ".$1" <<<"$names"; }
printf '| Azure check | Result |\n|---|---|\n' > "$report"
bad=0
check() { # check <title> <function>: reports the last line it prints as the result
  local title="$1" out; shift
  # A new shell, because bash ignores "set -e" inside an if, and a half-failed check would then count as passed.
  if out="$(bash -euo pipefail -c "$1" 2>&1)"; then echo "| ✅ $title | $(tail -1 <<<"$out" | cut -c1-150) |" >> "$report"
  else echo "$out" >&2; echo "| ❌ $title | see the log |" >> "$report"; bad=1; fi
}

vault_is_private() {
  az keyvault show --name "$(n key_vault)" --query properties.publicNetworkAccess -o tsv | grep -qi disabled
  az vm run-command invoke -g "$group" -n "$(n vm)" --command-id RunShellScript \
    --scripts "getent hosts $(n key_vault).vault.azure.net" --query 'value[0].message' -o tsv | grep -q '10\.21\.16\.'
  echo "closed to the internet, and a private address from inside"
}
load_balancer_answers() {
  sleep 60
  az vm run-command invoke -g "$group" -n "$(n vm)" --command-id RunShellScript \
    --scripts "curl -s -o /dev/null -w '%{http_code}' localhost:8080" --query 'value[0].message' -o tsv | grep -q 200
  az network lb show -g "$group" -n lbi-tools --query 'backendAddressPools[0].backendIPConfigurations | length(@)' -o tsv | grep -q 1
  echo "virtual machine healthy behind $(n load_balancer)"
}
policy_blocks_public_storage() {
  local out
  for _ in $(seq 20); do # a new policy takes a while to apply
    out="$(az storage account create -g "$group" -n "bad$RANDOM$RANDOM" --allow-blob-public-access true --sku Standard_LRS --tags owner=x 2>&1)" || true
    grep -q RequestDisallowedByPolicy <<<"$out" && { echo "refused by Azure Policy"; return; }
    az storage account list -g "$group" --query "[?starts_with(name,'bad')].name" -o tsv | xargs -r -n1 az storage account delete -y -g "$group" -n
    sleep 45
  done
  return 1
}
functions_handle_messages() {
  (cd functions && zip -qr ../functions.zip . -x 'tests/*')
  az functionapp deployment source config-zip -g "$group" -n "$(n function)" --src functions.zip --build-remote true --output none
  for _ in $(seq 20); do az functionapp function show -g "$group" -n "$(n function)" --function-name statement_arrived >/dev/null 2>&1 && break; sleep 15; done
  az eventgrid system-topic event-subscription create -g "$group" --system-topic-name "$(n system_topic)" --name statements \
    --endpoint-type azurefunction --endpoint "$(n function_id)/functions/statement_arrived" \
    --included-event-types Microsoft.Storage.BlobCreated --output none
  pip install -q azure-identity azure-servicebus azure-eventhub azure-storage-blob
  SB="$(n service_bus)" EH="$(n event_hubs)" ST="$(n storage)" python3 - <<'PY'
import os
from azure.identity import AzureCliCredential
from azure.eventhub import EventData, EventHubProducerClient
from azure.servicebus import ServiceBusClient, ServiceBusMessage
from azure.storage.blob import BlobServiceClient
me = AzureCliCredential()
with ServiceBusClient(os.environ["SB"] + ".servicebus.windows.net", me) as bus, bus.get_queue_sender("payment-notices") as sender:
    sender.send_messages([ServiceBusMessage('{"id":"azure-1","status":"SETTLED"}'), ServiceBusMessage("poison")])
with EventHubProducerClient(os.environ["EH"] + ".servicebus.windows.net", "audit", me) as hub:
    hub.send_batch([EventData('{"outcome":"done"}'), EventData('{"outcome":"refused"}')])
BlobServiceClient(f"https://{os.environ['ST']}.blob.core.windows.net", me).get_blob_client(
    "statements", "2027-01-04.camt053.xml").upload_blob(b"<Document/>", overwrite=True)
PY
  local seen
  for _ in $(seq 30); do
    seen="$(az monitor app-insights query --app "$(n app_insights)" --analytics-query \
      "traces | where message startswith 'NOTICE' or message startswith 'STATEMENT' or message startswith 'AUDIT' | summarize dcount(tostring(split(message, ' ')[0]))" \
      --query 'tables[0].rows[0][0]' -o tsv 2>/dev/null || echo 0)"
    [[ "$seen" == 3 ]] && { echo "all three seen in Application Insights"; return; }
    sleep 20
  done
  return 1
}
poison_is_dead_lettered() {
  for _ in $(seq 20); do
    [[ "$(az servicebus queue show -g "$group" --namespace-name "$(n service_bus)" -n payment-notices --query countDetails.deadLetterMessageCount -o tsv)" -ge 1 ]] \
      && { echo "after 3 tries"; return; }
    sleep 15
  done
  return 1
}
payment_on_aks() {
  az extension add --name log-analytics --yes >/dev/null 2>&1 || true
  az aks get-credentials -g "$group" -n "$(n aks)" --overwrite-existing
  az acr login -n "$(n acr)"
  mvn -B -ntp -q -f services/pom.xml -DskipTests -DskipITs package
  local registry; registry="$(n acr).azurecr.io/palisadoes"
  for service in ledger-service payments-service chain-gateway; do
    target=service; [[ $service == chain-gateway ]] && target=gateway
    docker build -q -f deploy/docker/Dockerfile --target "$target" --build-arg "SERVICE=$service" -t "$registry/$service:lab" .
    docker push -q "$registry/$service:lab"
  done
  (cd contracts && npm ci --silent)
  REGISTRY="$registry" scripts/kind-drills.sh aks.md
  sed -n '3,$s/^/  /p' aks.md >&2
  echo "$(grep -c '✅' aks.md) drills passed on the real cluster"
}
export names group
export -f n vault_is_private load_balancer_answers policy_blocks_public_storage functions_handle_messages poison_is_dead_lettered payment_on_aks
az config set extension.use_dynamic_install=yes_without_prompt --only-show-errors
check "Key Vault has no public door" vault_is_private
check "Internal load balancer" load_balancer_answers
check "Policy refuses public storage" policy_blocks_public_storage
check "Service Bus, Event Grid and Event Hubs reach the functions" functions_handle_messages
check "A poison message is set aside" poison_is_dead_lettered
check "Payments run on AKS" payment_on_aks
exit "$bad"
