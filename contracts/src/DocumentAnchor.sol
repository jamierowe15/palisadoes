// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
pragma solidity ^0.8.28;

/// @title DocumentAnchor
/// @notice Keeps private payment details off the chain. Only a salted hash is stored, so a party holding
///         the document and its salt can prove it, and nobody else learns anything.
contract DocumentAnchor {
    mapping(bytes32 commitment => uint64 anchoredAt) public anchors;

    event Anchored(bytes32 indexed commitment, address indexed by);

    error AlreadyAnchored();

    function anchor(bytes32 commitment) external {
        if (anchors[commitment] != 0) revert AlreadyAnchored();
        anchors[commitment] = uint64(block.timestamp);
        emit Anchored(commitment, msg.sender);
    }

    function verify(bytes calldata document, bytes32 salt) external view returns (bool) {
        return anchors[keccak256(abi.encode(salt, keccak256(document)))] != 0;
    }
}
