// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
pragma solidity ^0.8.28;

import {EntryPoint} from "@account-abstraction/contracts/core/EntryPoint.sol";
import {IEntryPoint} from "@account-abstraction/contracts/interfaces/IEntryPoint.sol";
import {PackedUserOperation} from "@account-abstraction/contracts/interfaces/PackedUserOperation.sol";
import {Vm} from "forge-std/Vm.sol";
import {TokenFixture} from "./Tokens.t.sol";
import {CustomerAccount} from "../src/CustomerAccount.sol";
import {BankPaymaster} from "../src/BankPaymaster.sol";
import {BatchDelegate} from "../src/BatchDelegate.sol";

contract AccountAbstractionTest is TokenFixture {
    IEntryPoint private entryPoint;
    CustomerAccount private account;
    BankPaymaster private paymaster;
    Vm.Wallet private owner;
    Vm.Wallet private approver;
    address private bundler = makeAddr("bundler");

    function setUp() public {
        deployToken();
        entryPoint = IEntryPoint(address(new EntryPoint()));
        owner = vm.createWallet("owner");
        approver = vm.createWallet("approver");
        account = new CustomerAccount(entryPoint, owner.addr, approver.addr, address(token), 1_000);
        paymaster = new BankPaymaster(entryPoint);
        vm.deal(address(this), 10 ether);
        paymaster.deposit{value: 5 ether}();
        paymaster.enrol(address(account), 1 ether);
        vm.prank(bank);
        token.mint("p1", address(account), 10_000);
        vm.deal(bundler, 1 ether);
    }

    function _op(bytes memory callData) private view returns (PackedUserOperation memory op) {
        op.sender = address(account);
        op.nonce = entryPoint.getNonce(address(account), 0);
        op.callData = callData;
        op.accountGasLimits = bytes32((uint256(300_000) << 128) | 300_000);
        op.preVerificationGas = 60_000;
        op.gasFees = bytes32((uint256(1 gwei) << 128) | 2 gwei);
        op.paymasterAndData = abi.encodePacked(address(paymaster), uint128(200_000), uint128(100_000));
    }

    function _sign(Vm.Wallet memory wallet, PackedUserOperation memory op) private returns (bytes memory) {
        (uint8 v, bytes32 r, bytes32 s) = vm.sign(wallet, entryPoint.getUserOpHash(op));
        return abi.encodePacked(r, s, v);
    }

    function _send(PackedUserOperation memory op) private {
        PackedUserOperation[] memory ops = new PackedUserOperation[](1);
        ops[0] = op;
        vm.prank(bundler, bundler);
        entryPoint.handleOps(ops, payable(bundler));
    }

    function test_customerPaysWithNoEther() public {
        PackedUserOperation memory op = _op(abi.encodeCall(CustomerAccount.pay, (omar, 400)));
        op.signature = _sign(owner, op);
        _send(op);
        assertEq(token.balanceOf(omar), 400);
        assertEq(address(account).balance, 0);
        assertLt(paymaster.gasAllowance(address(account)), 1 ether);
    }

    function test_operationCannotBeReplayed() public {
        PackedUserOperation memory op = _op(abi.encodeCall(CustomerAccount.pay, (omar, 400)));
        op.signature = _sign(owner, op);
        _send(op);
        vm.expectRevert(abi.encodeWithSelector(IEntryPoint.FailedOp.selector, 0, "AA25 invalid account nonce"));
        this.sendExternal(op);
    }

    function test_strangerSignatureIsRejected() public {
        PackedUserOperation memory op = _op(abi.encodeCall(CustomerAccount.pay, (omar, 400)));
        op.signature = _sign(approver, op);
        vm.expectRevert(abi.encodeWithSelector(IEntryPoint.FailedOp.selector, 0, "AA24 signature error"));
        this.sendExternal(op);
    }

    function test_overLimitMovesNothingUntilApproverSigns() public {
        PackedUserOperation memory op = _op(abi.encodeCall(CustomerAccount.pay, (omar, 5_000)));
        op.signature = _sign(owner, op);
        _send(op);
        assertEq(token.balanceOf(omar), 0, "inner call must fail");

        op = _op(abi.encodeCall(CustomerAccount.payApproved, (omar, 5_000)));
        op.signature = _sign(owner, op);
        vm.expectRevert(abi.encodeWithSelector(IEntryPoint.FailedOp.selector, 0, "AA24 signature error"));
        this.sendExternal(op);

        op.signature = bytes.concat(_sign(owner, op), _sign(approver, op));
        _send(op);
        assertEq(token.balanceOf(omar), 5_000);
    }

    function test_unenrolledAccountGetsNoFreeGas() public {
        paymaster.enrol(address(account), 0);
        PackedUserOperation memory op = _op(abi.encodeCall(CustomerAccount.pay, (omar, 1)));
        op.signature = _sign(owner, op);
        vm.expectRevert();
        this.sendExternal(op);
    }

    function test_directCallsAreRefused() public {
        vm.expectRevert();
        account.pay(omar, 1);
        vm.expectRevert(CustomerAccount.OnlyTokenCalls.selector);
        account.execute(address(token), 0, "");
    }

    function test_oneKeyCannotPlayBothRoles() public {
        vm.expectRevert(CustomerAccount.BadKeys.selector);
        new CustomerAccount(entryPoint, owner.addr, owner.addr, address(token), 1_000);
    }

    function sendExternal(PackedUserOperation calldata op) external {
        _send(op);
    }
}

contract DelegationTest is TokenFixture {
    BatchDelegate private delegate;
    Vm.Wallet private customer;
    address private relayer = makeAddr("relayer");

    function setUp() public {
        deployToken();
        delegate = new BatchDelegate();
        customer = vm.createWallet("customer");
        vm.prank(bank);
        token.mint("p1", customer.addr, 1_000);
    }

    function _delegate() private {
        Vm.SignedDelegation memory signed = vm.signDelegation(address(delegate), customer.privateKey);
        vm.attachDelegation(signed);
        vm.prank(relayer);
        (bool ok,) = customer.addr.call("");
        assertTrue(ok);
    }

    function _batch() private view returns (BatchDelegate.Call[] memory calls) {
        calls = new BatchDelegate.Call[](2);
        calls[0] = BatchDelegate.Call(address(token), 0, abi.encodeCall(token.transfer, (nadia, 300)));
        calls[1] = BatchDelegate.Call(address(token), 0, abi.encodeCall(token.transfer, (omar, 200)));
    }

    function _signature(Vm.Wallet memory wallet, BatchDelegate.Call[] memory calls) private returns (bytes memory) {
        BatchDelegate borrowed = BatchDelegate(payable(customer.addr));
        (uint8 v, bytes32 r, bytes32 s) =
            vm.sign(wallet, borrowed.batchDigest(calls, borrowed.nonce(), block.timestamp + 1 hours));
        return abi.encodePacked(r, s, v);
    }

    function test_relayerRunsSignedBatchForPlainAccount() public {
        _delegate();
        assertEq(customer.addr.code, abi.encodePacked(hex"ef0100", address(delegate)));
        BatchDelegate.Call[] memory calls = _batch();
        bytes memory signature = _signature(customer, calls);
        vm.prank(relayer);
        BatchDelegate(payable(customer.addr)).execute(calls, block.timestamp + 1 hours, signature);
        assertEq(token.balanceOf(nadia), 300);
        assertEq(token.balanceOf(omar), 200);
    }

    function test_batchCannotBeReplayed() public {
        _delegate();
        BatchDelegate.Call[] memory calls = _batch();
        bytes memory signature = _signature(customer, calls);
        BatchDelegate borrowed = BatchDelegate(payable(customer.addr));
        borrowed.execute(calls, block.timestamp + 1 hours, signature);
        vm.expectRevert(BatchDelegate.BadSignature.selector);
        borrowed.execute(calls, block.timestamp + 1 hours, signature);
    }

    function test_strangerCannotApproveBatch() public {
        _delegate();
        BatchDelegate.Call[] memory calls = _batch();
        bytes memory signature = _signature(vm.createWallet("thief"), calls);
        vm.expectRevert(BatchDelegate.BadSignature.selector);
        BatchDelegate(payable(customer.addr)).execute(calls, block.timestamp + 1 hours, signature);
    }

    function test_oneFailingCallUndoesTheBatch() public {
        _delegate();
        BatchDelegate.Call[] memory calls = _batch();
        calls[1].data = abi.encodeCall(token.transfer, (omar, 999_999));
        bytes memory signature = _signature(customer, calls);
        vm.expectRevert(abi.encodeWithSelector(BatchDelegate.CallFailed.selector, 1));
        BatchDelegate(payable(customer.addr)).execute(calls, block.timestamp + 1 hours, signature);
        assertEq(token.balanceOf(nadia), 0);
    }
}
