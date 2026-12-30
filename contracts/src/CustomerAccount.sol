// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
pragma solidity ^0.8.28;

import {BaseAccount} from "@account-abstraction/contracts/core/BaseAccount.sol";
import {IEntryPoint} from "@account-abstraction/contracts/interfaces/IEntryPoint.sol";
import {PackedUserOperation} from "@account-abstraction/contracts/interfaces/PackedUserOperation.sol";
import {SIG_VALIDATION_FAILED, SIG_VALIDATION_SUCCESS} from "@account-abstraction/contracts/core/Helpers.sol";
import {ECDSA} from "@openzeppelin/contracts/utils/cryptography/ECDSA.sol";

/// @title CustomerAccount
/// @notice ERC-4337 smart contract wallet with a daily limit that the owner's key alone cannot exceed.
///         A second key, the approver, must co-sign anything above it.
contract CustomerAccount is BaseAccount {
    IEntryPoint private immutable ENTRY_POINT;
    address public immutable owner;
    address public immutable approver;
    address public immutable token;
    uint256 public immutable dailyLimit;

    mapping(uint256 day => uint256) public spentOn;

    error OverDailyLimit(uint256 wanted, uint256 left);
    error OnlyTokenCalls();
    error BadKeys();

    constructor(IEntryPoint entryPoint_, address owner_, address approver_, address token_, uint256 dailyLimit_) {
        // One person holding both keys, or no key at all, would make the second signature meaningless.
        if (owner_ == address(0) || approver_ == address(0) || owner_ == approver_ || token_ == address(0)) {
            revert BadKeys();
        }
        ENTRY_POINT = entryPoint_;
        owner = owner_;
        approver = approver_;
        token = token_;
        dailyLimit = dailyLimit_;
    }

    function entryPoint() public view override returns (IEntryPoint) {
        return ENTRY_POINT;
    }

    /// @notice Owner-only path. Counts against the daily limit.
    function pay(address to, uint256 amount) external {
        _requireForExecute();
        uint256 today = block.timestamp / 1 days;
        uint256 left = dailyLimit - spentOn[today];
        if (amount > left) revert OverDailyLimit(amount, left);
        spentOn[today] += amount;
        _transfer(to, amount);
    }

    /// @notice Two-key path. The signature check below demands both keys for this selector.
    function payApproved(address to, uint256 amount) external {
        _requireForExecute();
        _transfer(to, amount);
    }

    /// @dev The inherited generic call functions would bypass the limit, so they are switched off.
    function execute(address, uint256, bytes calldata) external pure override {
        revert OnlyTokenCalls();
    }

    function executeBatch(Call[] calldata) external pure override {
        revert OnlyTokenCalls();
    }

    function _transfer(address to, uint256 amount) private {
        (bool ok, bytes memory data) = token.call(abi.encodeWithSignature("transfer(address,uint256)", to, amount));
        if (!ok) {
            assembly ("memory-safe") {
                revert(add(data, 32), mload(data))
            }
        }
        require(data.length == 0 || abi.decode(data, (bool)), "transfer returned false");
    }

    function _validateSignature(PackedUserOperation calldata op, bytes32 opHash)
        internal
        view
        override
        returns (uint256)
    {
        bool twoKeys = bytes4(op.callData) == this.payApproved.selector;
        if (op.signature.length != (twoKeys ? 130 : 65)) return SIG_VALIDATION_FAILED;
        if (!_signedBy(owner, opHash, op.signature[:65])) return SIG_VALIDATION_FAILED;
        if (twoKeys && !_signedBy(approver, opHash, op.signature[65:])) return SIG_VALIDATION_FAILED;
        return SIG_VALIDATION_SUCCESS;
    }

    function _signedBy(address who, bytes32 hash, bytes calldata signature) private pure returns (bool) {
        // The third value only details an error, and any error is a refusal here.
        // slither-disable-next-line unused-return
        (address signer, ECDSA.RecoverError err,) = ECDSA.tryRecoverCalldata(hash, signature);
        return err == ECDSA.RecoverError.NoError && signer == who;
    }
}
