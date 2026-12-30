# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
# Three kinds of message, three services:
#   Service Bus - a payment notice that one worker must handle, with retries and a dead-letter queue.
#   Event Grid  - "a statement file arrived", pushed to whoever cares.
#   Event Hubs  - a stream of audit events, read in order and replayable.
resource "azurerm_servicebus_namespace" "main" {
  name                = "sb-${var.name}-${var.suffix}"
  location            = var.location
  resource_group_name = var.resource_group
  sku                 = "Basic"
  local_auth_enabled  = false
  tags                = var.tags
}

resource "azurerm_servicebus_queue" "notices" {
  name               = "payment-notices"
  namespace_id       = azurerm_servicebus_namespace.main.id
  max_delivery_count = 3
}

resource "azurerm_eventhub_namespace" "main" {
  name                         = "evh-${var.name}-${var.suffix}"
  location                     = var.location
  resource_group_name          = var.resource_group
  sku                          = "Basic"
  capacity                     = 1
  local_authentication_enabled = false
  tags                         = var.tags
}

resource "azurerm_eventhub" "audit" {
  name              = "audit"
  namespace_id      = azurerm_eventhub_namespace.main.id
  partition_count   = 2
  message_retention = 1
}

resource "azurerm_storage_account" "statements" {
  name                            = "stpali${var.suffix}"
  location                        = var.location
  resource_group_name             = var.resource_group
  account_tier                    = "Standard"
  account_replication_type        = "LRS"
  allow_nested_items_to_be_public = false
  shared_access_key_enabled       = false
  min_tls_version                 = "TLS1_2"
  tags                            = var.tags
  blob_properties {
    versioning_enabled = true
    delete_retention_policy { days = 7 }
  }
}

resource "azurerm_private_endpoint" "statements" {
  name                = "pe-statements"
  location            = var.location
  resource_group_name = var.resource_group
  subnet_id           = var.subnets["endpoints"]
  tags                = var.tags
  private_service_connection {
    name                           = "blob"
    private_connection_resource_id = azurerm_storage_account.statements.id
    subresource_names              = ["blob"]
    is_manual_connection           = false
  }
  private_dns_zone_group {
    name                 = "blob"
    private_dns_zone_ids = [var.dns_zones["blob"]]
  }
}

resource "azurerm_storage_container" "statements" {
  name               = "statements"
  storage_account_id = azurerm_storage_account.statements.id
}

resource "azurerm_eventgrid_system_topic" "statements" {
  name                = "statement-files"
  location            = var.location
  resource_group_name = var.resource_group
  source_resource_id  = azurerm_storage_account.statements.id
  topic_type          = "Microsoft.Storage.StorageAccounts"
  tags                = var.tags
}

# The function host needs its own storage, and the consumption plan needs that storage to accept keys.
resource "azurerm_storage_account" "functions" {
  name                            = "stfn${var.suffix}"
  location                        = var.location
  resource_group_name             = var.resource_group
  account_tier                    = "Standard"
  account_replication_type        = "LRS"
  allow_nested_items_to_be_public = false
  min_tls_version                 = "TLS1_2"
  tags                            = var.tags
}

resource "azurerm_service_plan" "functions" {
  name                = "plan-functions"
  location            = var.location
  resource_group_name = var.resource_group
  os_type             = "Linux"
  sku_name            = "Y1"
  tags                = var.tags
}

resource "azurerm_linux_function_app" "main" {
  name                       = "func-${var.name}-${var.suffix}"
  location                   = var.location
  resource_group_name        = var.resource_group
  service_plan_id            = azurerm_service_plan.functions.id
  storage_account_name       = azurerm_storage_account.functions.name
  storage_account_access_key = azurerm_storage_account.functions.primary_access_key
  https_only                 = true
  tags                       = var.tags

  identity { type = "SystemAssigned" }
  site_config {
    application_insights_connection_string = azurerm_application_insights.main.connection_string
    application_stack { python_version = "3.12" }
  }
  app_settings = {
    # Names, not connection strings: the function signs in as itself.
    NOTICES__fullyQualifiedNamespace = "${azurerm_servicebus_namespace.main.name}.servicebus.windows.net"
    AUDIT__fullyQualifiedNamespace   = "${azurerm_eventhub_namespace.main.name}.servicebus.windows.net"
    SCM_DO_BUILD_DURING_DEPLOYMENT   = "true"
    ENABLE_ORYX_BUILD                = "true"
  }
}

locals {
  function = azurerm_linux_function_app.main.identity[0].principal_id
}

resource "azurerm_role_assignment" "messages" {
  for_each = {
    function-reads-notices = [azurerm_servicebus_namespace.main.id, "Azure Service Bus Data Receiver", local.function]
    function-reads-audit   = [azurerm_eventhub_namespace.main.id, "Azure Event Hubs Data Receiver", local.function]
    tester-sends-notices   = [azurerm_servicebus_namespace.main.id, "Azure Service Bus Data Sender", var.deployer_id]
    tester-sends-audit     = [azurerm_eventhub_namespace.main.id, "Azure Event Hubs Data Sender", var.deployer_id]
    tester-uploads         = [azurerm_storage_account.statements.id, "Storage Blob Data Contributor", var.deployer_id]
  }
  scope                = each.value[0]
  role_definition_name = each.value[1]
  principal_id         = each.value[2]
}

output "names" {
  value = {
    acr            = azurerm_container_registry.main.name
    aks            = azurerm_kubernetes_cluster.main.name
    function       = azurerm_linux_function_app.main.name
    function_id    = azurerm_linux_function_app.main.id
    service_bus    = azurerm_servicebus_namespace.main.name
    event_hubs     = azurerm_eventhub_namespace.main.name
    storage        = azurerm_storage_account.statements.name
    system_topic   = azurerm_eventgrid_system_topic.statements.name
    app_insights   = azurerm_application_insights.main.app_id
    key_vault      = azurerm_key_vault.main.name
    load_balancer  = azurerm_lb.tools.frontend_ip_configuration[0].private_ip_address
    vm             = azurerm_linux_virtual_machine.tools.name
    service_client = azurerm_user_assigned_identity.services.client_id
  }
}
