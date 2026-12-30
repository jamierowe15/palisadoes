# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
resource "azurerm_container_registry" "main" {
  name                = "acrpali${var.suffix}"
  location            = var.location
  resource_group_name = var.resource_group
  sku                 = "Basic"
  admin_enabled       = false
  tags                = var.tags
}

resource "azurerm_kubernetes_cluster" "main" {
  name                      = "aks-${var.name}"
  location                  = var.location
  resource_group_name       = var.resource_group
  dns_prefix                = var.name
  sku_tier                  = "Free"
  oidc_issuer_enabled       = true
  workload_identity_enabled = true
  azure_policy_enabled      = true
  automatic_upgrade_channel = "patch"
  node_os_upgrade_channel   = "NodeImage"
  tags                      = var.tags

  default_node_pool {
    name                        = "system"
    node_count                  = var.node_count
    vm_size                     = var.node_size
    vnet_subnet_id              = var.subnets["aks"]
    temporary_name_for_rotation = "rotate"
    upgrade_settings { max_surge = "10%" }
  }
  identity { type = "SystemAssigned" }
  network_profile {
    network_plugin      = "azure"
    network_plugin_mode = "overlay"
    network_policy      = "cilium"
    network_data_plane  = "cilium"
    pod_cidr            = "10.244.0.0/16"
    service_cidr        = "10.245.0.0/16"
    dns_service_ip      = "10.245.0.10"
  }
  oms_agent {
    log_analytics_workspace_id      = azurerm_log_analytics_workspace.main.id
    msi_auth_for_monitoring_enabled = true
  }
}

resource "azurerm_role_assignment" "aks_pulls_images" {
  scope                            = azurerm_container_registry.main.id
  role_definition_name             = "AcrPull"
  principal_id                     = azurerm_kubernetes_cluster.main.kubelet_identity[0].object_id
  skip_service_principal_aad_check = true
}

# One small virtual machine behind an internal load balancer. No public address: reach it with "az vm run-command".
resource "azurerm_network_interface" "tools" {
  name                = "nic-tools"
  location            = var.location
  resource_group_name = var.resource_group
  tags                = var.tags
  ip_configuration {
    name                          = "internal"
    subnet_id                     = var.subnets["tools"]
    private_ip_address_allocation = "Dynamic"
  }
}

resource "azurerm_linux_virtual_machine" "tools" {
  name                  = "vm-tools"
  location              = var.location
  resource_group_name   = var.resource_group
  size                  = "Standard_B1s"
  admin_username        = "lab"
  network_interface_ids = [azurerm_network_interface.tools.id]
  tags                  = var.tags
  custom_data = base64encode(<<-CLOUD
    #cloud-config
    write_files:
      - path: /etc/systemd/system/health.service
        content: |
          [Service]
          ExecStart=/usr/bin/python3 -m http.server 8080 --directory /srv
          DynamicUser=yes
          Restart=always
          [Install]
          WantedBy=multi-user.target
    runcmd:
      - systemctl enable --now health
  CLOUD
  )

  admin_ssh_key {
    username   = "lab"
    public_key = var.ssh_public_key
  }
  os_disk {
    caching              = "ReadWrite"
    storage_account_type = "Standard_LRS"
  }
  source_image_reference {
    publisher = "Canonical"
    offer     = "ubuntu-24_04-lts"
    sku       = "server"
    version   = "latest"
  }
  identity { type = "SystemAssigned" }
}

resource "azurerm_lb" "tools" {
  name                = "lbi-tools"
  location            = var.location
  resource_group_name = var.resource_group
  sku                 = "Standard"
  tags                = var.tags
  frontend_ip_configuration {
    name                          = "internal"
    subnet_id                     = var.subnets["tools"]
    private_ip_address_allocation = "Dynamic"
  }
}

resource "azurerm_lb_backend_address_pool" "tools" {
  name            = "tools"
  loadbalancer_id = azurerm_lb.tools.id
}

resource "azurerm_network_interface_backend_address_pool_association" "tools" {
  network_interface_id    = azurerm_network_interface.tools.id
  ip_configuration_name   = "internal"
  backend_address_pool_id = azurerm_lb_backend_address_pool.tools.id
}

resource "azurerm_lb_probe" "health" {
  name            = "health"
  loadbalancer_id = azurerm_lb.tools.id
  protocol        = "Http"
  port            = 8080
  request_path    = "/"
}

resource "azurerm_lb_rule" "health" {
  name                           = "health"
  loadbalancer_id                = azurerm_lb.tools.id
  protocol                       = "Tcp"
  frontend_port                  = 80
  backend_port                   = 8080
  frontend_ip_configuration_name = "internal"
  backend_address_pool_ids       = [azurerm_lb_backend_address_pool.tools.id]
  probe_id                       = azurerm_lb_probe.health.id
}
