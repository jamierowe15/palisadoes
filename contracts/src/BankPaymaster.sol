// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
pragma solidity ^0.8.28;

import {BasePaymaster} from "@account-abstraction/contracts/core/BasePaymaster.sol";
import {IEntryPoint} from "@account-abstraction/contracts/interfaces/IEntryPoint.sol";
import {PackedUserOperation} from "@account-abstraction/contracts/interfaces/PackedUserOperation.sol";

/// @title BankPaymaster
/// @notice The bank pays the gas, so customers never need to hold ether. Only enrolled accounts are
///         sponsored, each with its own allowance, so one customer cannot drain the pot.
contract BankPaymaster is BasePaymaster {
    mapping(address account => uint256) public gasAllowance;

    event Sponsored(address indexed account, uint256 gasCost);

    error NotSponsored(address account);

    constructor(IEntryPoint entryPoint_) BasePaymaster(entryPoint_) {}

    function enrol(address account, uint256 allowance) external onlyOwner {
        gasAllowance[account] = allowance;
    }

    /// @dev Reserves the worst case now, and gives back what was not used in _postOp.
    function _validatePaymasterUserOp(PackedUserOperation calldata op, bytes32, uint256 maxCost)
        internal
        override
        returns (bytes memory context, uint256 validationData)
    {
        uint256 left = gasAllowance[op.sender];
        if (left < maxCost) revert NotSponsored(op.sender);
        gasAllowance[op.sender] = left - maxCost;
        return (abi.encode(op.sender, maxCost), 0);
    }

    function _postOp(PostOpMode, bytes calldata context, uint256 actualGasCost, uint256) internal override {
        (address account, uint256 reserved) = abi.decode(context, (address, uint256));
        gasAllowance[account] += reserved - actualGasCost;
        emit Sponsored(account, actualGasCost);
    }
}
