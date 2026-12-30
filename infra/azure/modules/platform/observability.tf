# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
resource "azurerm_log_analytics_workspace" "main" {
  name                = "log-${var.name}"
  location            = var.location
  resource_group_name = var.resource_group
  sku                 = "PerGB2018"
  retention_in_days   = var.log_days
  daily_quota_gb      = 1
  tags                = var.tags
}

resource "azurerm_application_insights" "main" {
  name                = "appi-${var.name}"
  location            = var.location
  resource_group_name = var.resource_group
  workspace_id        = azurerm_log_analytics_workspace.main.id
  application_type    = "web"
  tags                = var.tags
}

resource "azurerm_monitor_action_group" "oncall" {
  name                = "on-call"
  resource_group_name = var.resource_group
  short_name          = "oncall"
  tags                = var.tags
  email_receiver {
    name          = "owner"
    email_address = var.alert_email
  }
}

resource "azurerm_monitor_metric_alert" "dead_letters" {
  name                = "payment-notices-dead-lettered"
  resource_group_name = var.resource_group
  scopes              = [azurerm_servicebus_namespace.main.id]
  description         = "A payment notice could not be processed. See docs/runbook.md."
  severity            = 1
  tags                = var.tags
  criteria {
    metric_namespace = "Microsoft.ServiceBus/namespaces"
    metric_name      = "DeadletteredMessages"
    aggregation      = "Maximum"
    operator         = "GreaterThan"
    threshold        = 0
  }
  action { action_group_id = azurerm_monitor_action_group.oncall.id }
}

# Who read which secret, and when.
resource "azurerm_monitor_diagnostic_setting" "vault" {
  name                       = "audit"
  target_resource_id         = azurerm_key_vault.main.id
  log_analytics_workspace_id = azurerm_log_analytics_workspace.main.id
  enabled_log { category = "AuditEvent" }
}
