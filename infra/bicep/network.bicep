// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
// The network module again, in Azure's own language. The Terraform version is the one that gets deployed.
// This one is compiled to an ARM template and compared with Azure ("what-if") without changing anything.
@description('Short name used in every resource name')
@minLength(3)
param name string

param location string = resourceGroup().location
param tags object = {}

var spokeSubnets = [
  { name: 'snet-aks', prefix: '10.21.0.0/20' }
  { name: 'snet-endpoints', prefix: '10.21.16.0/24' }
  { name: 'snet-tools', prefix: '10.21.17.0/24' }
]

resource denyAll 'Microsoft.Network/networkSecurityGroups@2024-05-01' = {
  name: 'nsg-${name}-tools'
  location: location
  tags: tags
  properties: {
    securityRules: [
      {
        name: 'deny-everything-else'
        properties: {
          priority: 4096
          direction: 'Inbound'
          access: 'Deny'
          protocol: '*'
          sourceAddressPrefix: '*'
          sourcePortRange: '*'
          destinationAddressPrefix: '*'
          destinationPortRange: '*'
        }
      }
    ]
  }
}

resource hub 'Microsoft.Network/virtualNetworks@2024-05-01' = {
  name: 'vnet-${name}-hub'
  location: location
  tags: tags
  properties: {
    addressSpace: { addressPrefixes: ['10.20.0.0/22'] }
    subnets: [{ name: 'AzureFirewallSubnet', properties: { addressPrefix: '10.20.0.0/26' } }]
  }
}

resource spoke 'Microsoft.Network/virtualNetworks@2024-05-01' = {
  name: 'vnet-${name}-spoke'
  location: location
  tags: tags
  properties: {
    addressSpace: { addressPrefixes: ['10.21.0.0/16'] }
    subnets: [
      for subnet in spokeSubnets: {
        name: subnet.name
        properties: {
          addressPrefix: subnet.prefix
          networkSecurityGroup: subnet.name == 'snet-tools' ? { id: denyAll.id } : null
        }
      }
    ]
  }
}

resource hubToSpoke 'Microsoft.Network/virtualNetworks/virtualNetworkPeerings@2024-05-01' = {
  parent: hub
  name: 'hub-to-spoke'
  properties: { remoteVirtualNetwork: { id: spoke.id } }
}

resource spokeToHub 'Microsoft.Network/virtualNetworks/virtualNetworkPeerings@2024-05-01' = {
  parent: spoke
  name: 'spoke-to-hub'
  properties: { remoteVirtualNetwork: { id: hub.id } }
}

output subnetNames array = [for (subnet, i) in spokeSubnets: spoke.properties.subnets[i].name]
