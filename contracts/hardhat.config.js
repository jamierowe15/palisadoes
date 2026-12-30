// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
import { defineConfig } from "hardhat/config";

// Hardhat compiles and deploys. Foundry tests. Both read the same source folder and compiler settings.
const key = process.env.DEPLOYER_KEY;

export default defineConfig({
  solidity: {
    version: "0.8.30",
    settings: { optimizer: { enabled: true, runs: 200 }, evmVersion: "cancun" },
    ...(process.env.SOLC_PATH ? { path: process.env.SOLC_PATH } : {}),
  },
  paths: { sources: "./src", tests: "./hardhat-tests" },
  networks: {
    target: {
      type: "http",
      url: process.env.RPC_URL ?? "http://127.0.0.1:8545",
      accounts: key ? [key] : [],
    },
  },
});
