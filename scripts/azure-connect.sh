#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
# Run once in Azure Cloud Shell (portal.azure.com, the >_ button). Lets one GitHub repository sign in to your
# subscription without a password. Usage: bash azure-connect.sh <github-owner/repository>
set -euo pipefail
repository="${1:?Usage: azure-connect.sh owner/repository}"
location="${2:-canadacentral}"
group=rg-palisadoes-github
name=id-palisadoes-github

subscription="$(az account show --query id -o tsv)"
az group create --name "$group" --location "$location" --output none
az identity create --name "$name" --resource-group "$group" --output none
az identity federated-credential create --name github --identity-name "$name" --resource-group "$group" \
  --issuer https://token.actions.githubusercontent.com --audiences api://AzureADTokenExchange \
  --subject "repo:$repository:environment:azure" --output none
principal="$(az identity show --name "$name" --resource-group "$group" --query principalId -o tsv)"

# Owner is broad. It is needed because the lab creates role assignments and policies. Remove it when finished:
#   az group delete --name rg-palisadoes-github
for _ in 1 2 3 4 5 6; do
  az role assignment create --assignee-object-id "$principal" --assignee-principal-type ServicePrincipal \
    --role Owner --scope "/subscriptions/$subscription" --output none && break
  sleep 10
done

echo
echo "Add these three in GitHub: Settings > Secrets and variables > Actions > Variables"
echo "  AZURE_CLIENT_ID        $(az identity show --name "$name" --resource-group "$group" --query clientId -o tsv)"
echo "  AZURE_TENANT_ID        $(az account show --query tenantId -o tsv)"
echo "  AZURE_SUBSCRIPTION_ID  $subscription"
