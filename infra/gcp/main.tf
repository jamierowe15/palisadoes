# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
# The same ideas on a second cloud: an image registry, and a pipeline that signs in with no stored key.
# Checked in CI, never deployed.
terraform {
  required_version = ">= 1.9"
  required_providers {
    google = {
      source  = "hashicorp/google"
      version = "~> 6.0"
    }
  }
}

variable "project" { type = string }

variable "repository" {
  type        = string
  description = "GitHub owner/name allowed to push images"
}

provider "google" {
  project = var.project
  region  = "northamerica-northeast2"
}

resource "google_artifact_registry_repository" "images" {
  repository_id = "palisadoes"
  format        = "DOCKER"
}

resource "google_service_account" "pipeline" {
  account_id = "palisadoes-pipeline"
}

resource "google_artifact_registry_repository_iam_member" "push" {
  repository = google_artifact_registry_repository.images.name
  role       = "roles/artifactregistry.writer"
  member     = "serviceAccount:${google_service_account.pipeline.email}"
}

resource "google_iam_workload_identity_pool" "github" {
  workload_identity_pool_id = "github"
}

resource "google_iam_workload_identity_pool_provider" "github" {
  workload_identity_pool_id          = google_iam_workload_identity_pool.github.workload_identity_pool_id
  workload_identity_pool_provider_id = "github"
  attribute_mapping                  = { "google.subject" = "assertion.sub", "attribute.repository" = "assertion.repository" }
  attribute_condition                = "assertion.repository == '${var.repository}'"
  oidc { issuer_uri = "https://token.actions.githubusercontent.com" }
}

resource "google_service_account_iam_member" "github" {
  service_account_id = google_service_account.pipeline.name
  role               = "roles/iam.workloadIdentityUser"
  member             = "principalSet://iam.googleapis.com/${google_iam_workload_identity_pool.github.name}/attribute.repository/${var.repository}"
}
