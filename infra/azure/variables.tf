# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
variable "subscription_id" { type = string }

variable "environment" {
  type    = string
  default = "dev"
  validation {
    condition     = contains(["dev", "test"], var.environment)
    error_message = "Use dev or test."
  }
}

variable "suffix" {
  type        = string
  description = "Short unique text. Storage, vault and registry names must be unique in the world."
  validation {
    condition     = can(regex("^[a-z0-9]{4,8}$", var.suffix))
    error_message = "Use 4 to 8 lowercase letters or digits."
  }
}

variable "location" {
  type    = string
  default = "canadacentral"
}

variable "node_size" {
  type    = string
  default = "Standard_B2ms"
}

variable "owner" {
  type    = string
  default = "lab"
}

variable "expires" {
  type        = string
  description = "When this should be gone. A leftover resource with an old date is safe to delete."
}

variable "alert_email" { type = string }

variable "ssh_public_key" { type = string }

variable "enable_edge" {
  type    = bool
  default = false
}

variable "enable_budget" {
  type        = bool
  description = "Some student and sponsored subscriptions do not allow budgets."
  default     = false
}

variable "budget_start" {
  type        = string
  description = "First day of a month. Azure accepts the current month or a later one."
  default     = "2027-01-01T00:00:00Z"
}
