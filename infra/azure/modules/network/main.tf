# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
variable "name" { type = string }
variable "location" { type = string }
variable "resource_group" { type = string }
variable "tags" { type = map(string) }

# Hub and spoke: shared security lives in the hub, workloads in the spoke.
resource "azurerm_virtual_network" "hub" {
  name                = "vnet-${var.name}-hub"
  location            = var.location
  resource_group_name = var.resource_group
  address_space       = ["10.20.0.0/22"]
  tags                = var.tags
}

resource "azurerm_virtual_network" "spoke" {
  name                = "vnet-${var.name}-spoke"
  location            = var.location
  resource_group_name = var.resource_group
  address_space       = ["10.21.0.0/16"]
  tags                = var.tags
}

resource "azurerm_virtual_network_peering" "hub_to_spoke" {
  name                      = "hub-to-spoke"
  resource_group_name       = var.resource_group
  virtual_network_name      = azurerm_virtual_network.hub.name
  remote_virtual_network_id = azurerm_virtual_network.spoke.id
}

resource "azurerm_virtual_network_peering" "spoke_to_hub" {
  name                      = "spoke-to-hub"
  resource_group_name       = var.resource_group
  virtual_network_name      = azurerm_virtual_network.spoke.name
  remote_virtual_network_id = azurerm_virtual_network.hub.id
}

# Azure requires this exact name for a firewall's subnet.
resource "azurerm_subnet" "firewall" {
  name                 = "AzureFirewallSubnet"
  resource_group_name  = var.resource_group
  virtual_network_name = azurerm_virtual_network.hub.name
  address_prefixes     = ["10.20.0.0/26"]
}

resource "azurerm_subnet" "spoke" {
  for_each             = { aks = "10.21.0.0/20", endpoints = "10.21.16.0/24", tools = "10.21.17.0/24" }
  name                 = "snet-${each.key}"
  resource_group_name  = var.resource_group
  virtual_network_name = azurerm_virtual_network.spoke.name
  address_prefixes     = [each.value]
}

resource "azurerm_network_security_group" "tools" {
  name                = "nsg-${var.name}-tools"
  location            = var.location
  resource_group_name = var.resource_group
  tags                = var.tags

  security_rule {
    name                       = "allow-health-from-spoke"
    priority                   = 100
    direction                  = "Inbound"
    access                     = "Allow"
    protocol                   = "Tcp"
    source_address_prefix      = "10.21.0.0/16"
    source_port_range          = "*"
    destination_address_prefix = "*"
    destination_port_range     = "8080"
  }
  security_rule {
    name                       = "allow-load-balancer-probe"
    priority                   = 110
    direction                  = "Inbound"
    access                     = "Allow"
    protocol                   = "Tcp"
    source_address_prefix      = "AzureLoadBalancer"
    source_port_range          = "*"
    destination_address_prefix = "*"
    destination_port_range     = "8080"
  }
  # The default rules would let the whole virtual network in. This closes that.
  security_rule {
    name                       = "deny-everything-else"
    priority                   = 4096
    direction                  = "Inbound"
    access                     = "Deny"
    protocol                   = "*"
    source_address_prefix      = "*"
    source_port_range          = "*"
    destination_address_prefix = "*"
    destination_port_range     = "*"
  }
}

resource "azurerm_subnet_network_security_group_association" "tools" {
  subnet_id                 = azurerm_subnet.spoke["tools"].id
  network_security_group_id = azurerm_network_security_group.tools.id
}

# Makes the public names of the vault and the storage account resolve to their private addresses in here.
resource "azurerm_private_dns_zone" "zone" {
  for_each            = { vault = "privatelink.vaultcore.azure.net", blob = "privatelink.blob.core.windows.net" }
  name                = each.value
  resource_group_name = var.resource_group
  tags                = var.tags
}

resource "azurerm_private_dns_zone_virtual_network_link" "spoke" {
  for_each              = azurerm_private_dns_zone.zone
  name                  = "spoke"
  resource_group_name   = var.resource_group
  private_dns_zone_name = each.value.name
  virtual_network_id    = azurerm_virtual_network.spoke.id
}

output "subnets" {
  value = merge({ firewall = azurerm_subnet.firewall.id }, { for name, subnet in azurerm_subnet.spoke : name => subnet.id })
}

output "dns_zones" {
  value = { for name, zone in azurerm_private_dns_zone.zone : name => zone.id }
}
