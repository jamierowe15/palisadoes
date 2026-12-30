// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
// Deploys every contract to the chain at RPC_URL and writes their addresses to deployments/addresses.json.
import { mkdir, writeFile } from "node:fs/promises";
import { artifacts } from "hardhat";
import { Contract, ContractFactory, Interface, JsonRpcProvider, NonceManager, Wallet } from "ethers";

const provider = new JsonRpcProvider(process.env.RPC_URL ?? "http://127.0.0.1:8545", undefined, { cacheTimeout: -1 });
const deployer = new NonceManager(new Wallet(process.env.DEPLOYER_KEY, provider));
const admin = await deployer.getAddress();

async function deploy(name, ...args) {
  const artifact = await artifacts.readArtifact(name);
  const contract = await new ContractFactory(artifact.abi, artifact.bytecode, deployer).deploy(...args);
  await contract.waitForDeployment();
  const address = await contract.getAddress();
  console.log(name.padEnd(22), address);
  return address;
}

const { abi } = await artifacts.readArtifact("DepositToken");
const implementation = await deploy("DepositToken");
const proxy = await deploy("TokenProxy", implementation, new Interface(abi).encodeFunctionData("initialize", [admin]));
const addresses = {
  token: proxy,
  certificate: await deploy("DepositCertificate", proxy),
  multiCurrency: await deploy("MultiCurrencyToken", admin),
  anchor: await deploy("DocumentAnchor"),
};
if ((await new Contract(proxy, abi, provider).symbol()) !== "pCAD") throw new Error("The proxy does not work");

await mkdir("deployments", { recursive: true });
await writeFile("deployments/addresses.json", JSON.stringify(addresses, null, 2) + "\n");
