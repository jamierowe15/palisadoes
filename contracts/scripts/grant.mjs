// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
// Usage: node scripts/grant.mjs <address>. Lets the gateway's signing key mint and burn, and gives it gas money.
import { readFile } from "node:fs/promises";
import { Contract, JsonRpcProvider, NonceManager, Wallet, id, parseEther } from "ethers";

const operator = process.argv[2];
const provider = new JsonRpcProvider(process.env.RPC_URL ?? "http://127.0.0.1:8545", undefined, { cacheTimeout: -1 });
const deployer = new NonceManager(new Wallet(process.env.DEPLOYER_KEY, provider));
const { token } = JSON.parse(await readFile("deployments/addresses.json", "utf8"));
const contract = new Contract(token, ["function grantRole(bytes32,address)", "function hasRole(bytes32,address) view returns (bool)"], deployer);

await (await deployer.sendTransaction({ to: operator, value: parseEther("10") })).wait();
for (const role of ["MINTER_ROLE", "BURNER_ROLE"]) {
  await (await contract.grantRole(id(role), operator)).wait();
  if (!(await contract.hasRole(id(role), operator))) throw new Error(`${role} was not granted`);
}
console.log("Granted MINTER_ROLE and BURNER_ROLE to", operator);
