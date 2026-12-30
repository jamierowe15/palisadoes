// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
// Account abstraction, live on a local Anvil chain, with a minimal bundler written here.
//   1. ERC-4337: a customer with no ether pays someone. The bank's paymaster covers the gas.
//   2. EIP-7702: an ordinary account borrows batch code, and a relayer submits two payments as one.
import { readFile } from "node:fs/promises";
import {
  AbiCoder, Contract, ContractFactory, JsonRpcProvider, NonceManager, Wallet, concat, id, keccak256, parseEther, toBeHex, zeroPadValue,
} from "ethers";

const provider = new JsonRpcProvider(process.env.RPC_URL ?? "http://127.0.0.1:8545", undefined, { cacheTimeout: -1 });
const bank = new NonceManager(new Wallet(process.env.DEPLOYER_KEY, provider));
const bundler = new Wallet(Wallet.createRandom().privateKey, provider);
const [customer, approver, plain] = [1, 2, 3].map(() => new Wallet(Wallet.createRandom().privateKey, provider));
const [shop, landlord] = [Wallet.createRandom().address, Wallet.createRandom().address];
const bankAddress = await bank.getAddress();

const artifact = async (file, name = file) => JSON.parse(await readFile(`out/${file}.sol/${name}.json`, "utf8"));
async function deploy(name, ...args) {
  const { abi, bytecode } = await artifact(name);
  const contract = await new ContractFactory(abi, bytecode.object, bank).deploy(...args);
  await contract.waitForDeployment();
  return contract;
}
const done = async (sending) => (await sending).wait();
function check(ok, what) {
  if (!ok) throw new Error(`FAILED: ${what}`);
  console.log("✅", what);
}

const { abi: tokenAbi } = await artifact("DepositToken");
const logic = await deploy("DepositToken");
const proxy = await deploy("TokenProxy", logic, logic.interface.encodeFunctionData("initialize", [bankAddress]));
const token = new Contract(await proxy.getAddress(), tokenAbi, bank);
await done(token.grantRole(id("MINTER_ROLE"), bankAddress));
await done(bank.sendTransaction({ to: bundler.address, value: parseEther("5") }));

// ---- ERC-4337 ----
const entryPoint = await deploy("EntryPoint");
const paymaster = await deploy("BankPaymaster", entryPoint);
const account = await deploy("CustomerAccount", entryPoint, customer.address, approver.address, token, 1_000);
const accountAddress = await account.getAddress();
await done(paymaster.deposit({ value: parseEther("5") }));
await done(paymaster.enrol(accountAddress, parseEther("1")));
await done(token.mint(id("demo-1"), accountAddress, 10_000));

const pair = (high, low) => concat([zeroPadValue(toBeHex(high), 16), zeroPadValue(toBeHex(low), 16)]);
const operation = {
  sender: accountAddress,
  nonce: await entryPoint.getNonce(accountAddress, 0),
  initCode: "0x",
  callData: account.interface.encodeFunctionData("pay", [shop, 400]),
  accountGasLimits: pair(300_000, 300_000),
  preVerificationGas: 60_000,
  gasFees: pair(1_000_000_000, 5_000_000_000),
  paymasterAndData: concat([await paymaster.getAddress(), pair(200_000, 100_000)]),
  signature: "0x",
};
operation.signature = customer.signingKey.sign(await entryPoint.getUserOpHash(operation)).serialized;

/** What a bundler does: try the operation for free first, and only pay to send it if it works. */
async function bundle(op) {
  const asBundler = entryPoint.connect(bundler);
  await asBundler.handleOps.staticCall([op], bundler.address);
  return done(asBundler.handleOps([op], bundler.address, { gasLimit: 2_000_000 }));
}
await bundle(operation);
check((await token.balanceOf(shop)) === 400n, "ERC-4337: a customer with no ether paid the shop");
check((await provider.getBalance(accountAddress)) === 0n, "ERC-4337: the paymaster covered the gas");
check(await bundle(operation).then(() => false, () => true), "ERC-4337: the bundler refuses a replayed operation");

// ---- EIP-7702 ----
const delegate = await deploy("BatchDelegate");
await done(token.mint(id("demo-2"), plain.address, 1_000));
const authorization = await plain.authorize({ address: await delegate.getAddress(), nonce: 0 });
await done(bundler.sendTransaction({ type: 4, to: plain.address, authorizationList: [authorization] }));
const borrowed = new Contract(plain.address, delegate.interface, bundler);
const calls = [[shop, 100], [landlord, 700]].map(([to, amount]) =>
  [token.target, 0, token.interface.encodeFunctionData("transfer", [to, amount])]);
const deadline = (await provider.getBlock("latest")).timestamp + 3600;
const { chainId } = await provider.getNetwork();
// EIP-712: the customer's wallet shows named fields to approve, not an unreadable hash.
const signature = await plain.signTypedData(
  { name: "PalisadoesBatch", version: "1", chainId, verifyingContract: plain.address },
  { Batch: [{ name: "callsHash", type: "bytes32" }, { name: "nonce", type: "uint256" }, { name: "deadline", type: "uint256" }] },
  {
    callsHash: keccak256(AbiCoder.defaultAbiCoder().encode(["tuple(address,uint256,bytes)[]"], [calls])),
    nonce: await borrowed.nonce(),
    deadline,
  });
await done(borrowed.execute(calls, deadline, signature));
check((await token.balanceOf(landlord)) === 700n, "EIP-7702: one signature, two payments, sent by a relayer");
check((await provider.getCode(plain.address)).startsWith("0xef0100"), "EIP-7702: the account points at the batch code");
check(await borrowed.execute.staticCall(calls, deadline, signature).then(() => false, () => true),
  "EIP-712: the signature cannot be used twice");
provider.destroy();
