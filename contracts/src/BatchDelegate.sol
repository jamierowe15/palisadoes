// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
pragma solidity ^0.8.28;

import {ECDSA} from "@openzeppelin/contracts/utils/cryptography/ECDSA.sol";

/// @title BatchDelegate
/// @notice Code that an ordinary account borrows through EIP-7702 to run several calls as one.
/// @dev Storage lives in the borrowing account, so it sits in its own ERC-7201 style slot. The EIP-712 domain
///      names address(this), which is the borrowing account, so a signature works for that account alone.
contract BatchDelegate {
    struct Call {
        address to;
        uint256 value;
        bytes data;
    }

    bytes32 private constant NONCE_SLOT = keccak256("palisadoes.batch-delegate.nonce");
    bytes32 private constant DOMAIN_TYPEHASH =
        keccak256("EIP712Domain(string name,string version,uint256 chainId,address verifyingContract)");
    bytes32 public constant BATCH_TYPEHASH = keccak256("Batch(bytes32 callsHash,uint256 nonce,uint256 deadline)");

    error Expired();
    error BadSignature();
    error CallFailed(uint256 index);

    receive() external payable {}

    function nonce() public view returns (uint256 value) {
        bytes32 slot = NONCE_SLOT;
        assembly ("memory-safe") {
            value := sload(slot)
        }
    }

    /// @notice Anyone may submit the batch and pay its gas, but only the account's own key can approve it.
    function execute(Call[] calldata calls, uint256 deadline, bytes calldata signature) external payable {
        if (block.timestamp > deadline) revert Expired();
        uint256 current = nonce();
        bytes32 digest = batchDigest(calls, current, deadline);
        if (ECDSA.recover(digest, signature) != address(this)) revert BadSignature();

        bytes32 slot = NONCE_SLOT;
        assembly ("memory-safe") {
            sstore(slot, add(current, 1))
        }
        for (uint256 i = 0; i < calls.length; ++i) {
            // Sending where the owner signed for is the purpose. Nothing here runs without that signature.
            // slither-disable-next-line arbitrary-send-eth
            (bool ok,) = calls[i].to.call{value: calls[i].value}(calls[i].data);
            if (!ok) revert CallFailed(i);
        }
    }

    function batchDigest(Call[] calldata calls, uint256 atNonce, uint256 deadline) public view returns (bytes32) {
        bytes32 domain = keccak256(
            abi.encode(DOMAIN_TYPEHASH, keccak256("PalisadoesBatch"), keccak256("1"), block.chainid, address(this))
        );
        bytes32 body = keccak256(abi.encode(BATCH_TYPEHASH, keccak256(abi.encode(calls)), atNonce, deadline));
        return keccak256(abi.encodePacked("\x19\x01", domain, body));
    }
}
