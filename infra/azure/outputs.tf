# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
output "resource_group" { value = azurerm_resource_group.main.name }
output "platform" { value = module.platform.names }
