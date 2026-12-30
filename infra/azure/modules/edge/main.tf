# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
variable "name" { type = string }
variable "suffix" { type = string }
variable "location" { type = string }
variable "resource_group" { type = string }
variable "tags" { type = map(string) }
variable "firewall_subnet" { type = string }
variable "owner_email" { type = string }

resource "azurerm_public_ip" "firewall" {
  name                = "pip-firewall"
  location            = var.location
  resource_group_name = var.resource_group
  allocation_method   = "Static"
  sku                 = "Standard"
  tags                = var.tags
}

resource "azurerm_firewall_policy" "main" {
  name                = "fwp-${var.name}"
  location            = var.location
  resource_group_name = var.resource_group
  sku                 = "Standard"
  tags                = var.tags
}

resource "azurerm_firewall_policy_rule_collection_group" "out" {
  name               = "outbound"
  firewall_policy_id = azurerm_firewall_policy.main.id
  priority           = 200
  application_rule_collection {
    name     = "allowed-sites"
    priority = 200
    action   = "Allow"
    rule {
      name              = "container-images"
      source_addresses  = ["10.21.0.0/16"]
      destination_fqdns = ["*.azurecr.io", "mcr.microsoft.com", "*.data.mcr.microsoft.com"]
      protocols {
        type = "Https"
        port = 443
      }
    }
  }
}

resource "azurerm_firewall" "main" {
  name                = "fw-${var.name}"
  location            = var.location
  resource_group_name = var.resource_group
  sku_name            = "AZFW_VNet"
  sku_tier            = "Standard"
  firewall_policy_id  = azurerm_firewall_policy.main.id
  tags                = var.tags
  ip_configuration {
    name                 = "main"
    subnet_id            = var.firewall_subnet
    public_ip_address_id = azurerm_public_ip.firewall.id
  }
}

resource "azurerm_api_management" "main" {
  name                = "apim-${var.name}-${var.suffix}"
  location            = var.location
  resource_group_name = var.resource_group
  publisher_name      = "Palisadoes"
  publisher_email     = var.owner_email
  sku_name            = "Consumption_0"
  tags                = var.tags
}

resource "azurerm_cdn_frontdoor_profile" "main" {
  name                = "afd-${var.name}"
  resource_group_name = var.resource_group
  sku_name            = "Standard_AzureFrontDoor"
  tags                = var.tags
}

resource "azurerm_cdn_frontdoor_endpoint" "main" {
  name                     = "pali-${var.suffix}"
  cdn_frontdoor_profile_id = azurerm_cdn_frontdoor_profile.main.id
  tags                     = var.tags
}
