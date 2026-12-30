# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
variable "name" { type = string }
variable "suffix" { type = string }
variable "location" { type = string }
variable "resource_group" { type = string }
variable "resource_group_id" { type = string }
variable "tags" { type = map(string) }
variable "subnets" { type = map(string) }
variable "dns_zones" { type = map(string) }
variable "tenant_id" { type = string }
variable "deployer_id" { type = string }
variable "node_count" { type = number }
variable "node_size" { type = string }
variable "log_days" { type = number }
variable "ssh_public_key" { type = string }
variable "alert_email" { type = string }
