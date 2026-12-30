# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
resource "azurerm_key_vault" "main" {
  name                          = "kv-pali-${var.suffix}"
  location                      = var.location
  resource_group_name           = var.resource_group
  tenant_id                     = var.tenant_id
  sku_name                      = "standard"
  rbac_authorization_enabled    = true
  public_network_access_enabled = false
  soft_delete_retention_days    = 7
  tags                          = var.tags
}

resource "azurerm_private_endpoint" "vault" {
  name                = "pe-vault"
  location            = var.location
  resource_group_name = var.resource_group
  subnet_id           = var.subnets["endpoints"]
  tags                = var.tags
  private_service_connection {
    name                           = "vault"
    private_connection_resource_id = azurerm_key_vault.main.id
    subresource_names              = ["vault"]
    is_manual_connection           = false
  }
  private_dns_zone_group {
    name                 = "vault"
    private_dns_zone_ids = [var.dns_zones["vault"]]
  }
}

resource "azurerm_user_assigned_identity" "services" {
  name                = "id-${var.name}-services"
  location            = var.location
  resource_group_name = var.resource_group
  tags                = var.tags
}

# Workload identity: a pod with this service account becomes this identity. No password exists to leak.
resource "azurerm_federated_identity_credential" "services" {
  name                      = "kubernetes"
  user_assigned_identity_id = azurerm_user_assigned_identity.services.id
  audience                  = ["api://AzureADTokenExchange"]
  issuer                    = azurerm_kubernetes_cluster.main.oidc_issuer_url
  subject                   = "system:serviceaccount:palisadoes:palisadoes"
}

resource "azurerm_role_assignment" "services_read_secrets" {
  scope                = azurerm_key_vault.main.id
  role_definition_name = "Key Vault Secrets User"
  principal_id         = azurerm_user_assigned_identity.services.principal_id
}

# Guard rails: Azure itself refuses these, whoever tries.
resource "azurerm_policy_definition" "guard" {
  for_each = {
    no-public-storage = {
      title = "Storage accounts must not allow public blobs"
      rule = {
        if = { allOf = [
          { field = "type", equals = "Microsoft.Storage/storageAccounts" },
          { field = "Microsoft.Storage/storageAccounts/allowBlobPublicAccess", notEquals = false },
        ] }
        then = { effect = "deny" }
      }
    }
    owner-tag = {
      title = "Storage accounts must have an owner tag"
      rule = {
        if = { allOf = [
          { field = "type", equals = "Microsoft.Storage/storageAccounts" },
          { field = "tags['owner']", exists = "false" },
        ] }
        then = { effect = "deny" }
      }
    }
  }
  name         = "palisadoes-${each.key}-${var.suffix}"
  policy_type  = "Custom"
  mode         = "All"
  display_name = each.value.title
  policy_rule  = jsonencode(each.value.rule)
}

resource "azurerm_resource_group_policy_assignment" "guard" {
  for_each             = azurerm_policy_definition.guard
  name                 = each.key
  resource_group_id    = var.resource_group_id
  policy_definition_id = each.value.id
}
