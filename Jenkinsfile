// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
// The Java and contract stages of .github/workflows/ci.yml, for a team that runs Jenkins.
pipeline {
  agent none
  options { timeout(time: 40, unit: 'MINUTES'); disableConcurrentBuilds(abortPrevious: true) }
  stages {
    stage('Check') {
      parallel {
        stage('Contracts') {
          agent { docker { image 'ghcr.io/foundry-rs/foundry:v1.7.1'; args '--entrypoint=' } }
          steps {
            dir('contracts') {
              sh 'git clone -q --depth 1 --branch v1.9.7 https://github.com/foundry-rs/forge-std lib/forge-std || true'
              sh 'forge test'
            }
          }
        }
        stage('Java unit tests') {
          agent { docker { image 'maven:3.9-eclipse-temurin-21'; args '-v maven-cache:/root/.m2' } }
          steps { sh 'mvn -B -ntp -f services/pom.xml test' }
          post { always { junit 'services/*/target/surefire-reports/*.xml' } }
        }
      }
    }
  }
}
