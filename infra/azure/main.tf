terraform {
  required_version = ">= 1.9"
  required_providers {
    azurerm = {
      source  = "hashicorp/azurerm"
      version = "~> 4.81"
    }
  }
}

provider "azurerm" {
  subscription_id     = var.subscription_id
  storage_use_azuread = true
  features {
    key_vault { purge_soft_delete_on_destroy = true }
    resource_group { prevent_deletion_if_contains_resources = false }
  }
}

data "azurerm_client_config" "me" {}

locals {
  # Every environment gets different sizes from the same code.
  sizes = {
    dev  = { nodes = 1, log_days = 30 }
    test = { nodes = 2, log_days = 30 }
  }
  size = local.sizes[var.environment]
  name = "palisadoes-${var.environment}"
  tags = { project = "palisadoes", environment = var.environment, owner = var.owner, expires = var.expires }
}

resource "azurerm_resource_group" "main" {
  name     = "rg-${local.name}-${var.suffix}"
  location = var.location
  tags     = local.tags
}

module "network" {
  source         = "./modules/network"
  name           = local.name
  location       = var.location
  resource_group = azurerm_resource_group.main.name
  tags           = local.tags
}

module "platform" {
  source            = "./modules/platform"
  name              = local.name
  suffix            = var.suffix
  location          = var.location
  resource_group    = azurerm_resource_group.main.name
  resource_group_id = azurerm_resource_group.main.id
  tags              = local.tags
  subnets           = module.network.subnets
  dns_zones         = module.network.dns_zones
  tenant_id         = data.azurerm_client_config.me.tenant_id
  deployer_id       = data.azurerm_client_config.me.object_id
  node_count        = local.size.nodes
  node_size         = var.node_size
  log_days          = local.size.log_days
  ssh_public_key    = var.ssh_public_key
  alert_email       = var.alert_email
}

# Firewall and Front Door bill by the hour, so they stay off unless asked for.
module "edge" {
  source          = "./modules/edge"
  count           = var.enable_edge ? 1 : 0
  name            = local.name
  suffix          = var.suffix
  location        = var.location
  resource_group  = azurerm_resource_group.main.name
  tags            = local.tags
  firewall_subnet = module.network.subnets["firewall"]
  owner_email     = var.alert_email
}

resource "azurerm_consumption_budget_resource_group" "cap" {
  count             = var.enable_budget ? 1 : 0
  name              = "monthly-cap"
  resource_group_id = azurerm_resource_group.main.id
  amount            = 20
  time_grain        = "Monthly"

  time_period {
    start_date = formatdate("YYYY-MM-01'T'00:00:00'Z'", plantimestamp())
  }
  notification {
    operator       = "GreaterThan"
    threshold      = 50
    contact_emails = [var.alert_email]
  }
  lifecycle {
    ignore_changes = [time_period]
  }
}
