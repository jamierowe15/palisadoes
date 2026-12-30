// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
pragma solidity ^0.8.28;

import {ERC20Upgradeable} from "@openzeppelin/contracts-upgradeable/token/ERC20/ERC20Upgradeable.sol";
import {ERC20PermitUpgradeable} from "@openzeppelin/contracts-upgradeable/token/ERC20/extensions/ERC20PermitUpgradeable.sol";
import {PausableUpgradeable} from "@openzeppelin/contracts-upgradeable/utils/PausableUpgradeable.sol";
import {AccessControlUpgradeable} from "@openzeppelin/contracts-upgradeable/access/AccessControlUpgradeable.sol";
import {UUPSUpgradeable} from "@openzeppelin/contracts/proxy/utils/UUPSUpgradeable.sol";

/// @title DepositToken
/// @notice One token is one cent of a customer's bank deposit. The bank ledger is the source of truth:
///         tokens are minted only after money is held there, and burned before money is released.
contract DepositToken is
    ERC20Upgradeable,
    ERC20PermitUpgradeable,
    PausableUpgradeable,
    AccessControlUpgradeable,
    UUPSUpgradeable
{
    bytes32 public constant MINTER_ROLE = keccak256("MINTER_ROLE");
    bytes32 public constant BURNER_ROLE = keccak256("BURNER_ROLE");
    bytes32 public constant PAUSER_ROLE = keccak256("PAUSER_ROLE");
    bytes32 public constant COMPLIANCE_ROLE = keccak256("COMPLIANCE_ROLE");
    bytes32 public constant UPGRADER_ROLE = keccak256("UPGRADER_ROLE");

    /// @notice A payment reference can mint once and burn once, ever. This is the last line of defence
    ///         against double-processing if every off-chain check fails.
    mapping(bytes32 ref => bool) public mintUsed;
    mapping(bytes32 ref => bool) public burnUsed;
    mapping(address account => bool) public frozen;

    event Minted(bytes32 indexed ref, address indexed to, uint256 amount);
    event Burned(bytes32 indexed ref, address indexed from, uint256 amount);
    event Frozen(address indexed account, bool isFrozen);

    error ReferenceAlreadyUsed(bytes32 ref);
    error AccountFrozen(address account);
    error ZeroAmount();

    /// @custom:oz-upgrades-unsafe-allow constructor
    constructor() {
        _disableInitializers();
    }

    function initialize(address admin) external initializer {
        __ERC20_init("Palisadoes Deposit CAD", "pCAD");
        __ERC20Permit_init("Palisadoes Deposit CAD");
        __Pausable_init();
        __AccessControl_init();
        _grantRole(DEFAULT_ADMIN_ROLE, admin);
    }

    /// @dev Two decimals, because one token unit is one cent.
    function decimals() public pure override returns (uint8) {
        return 2;
    }

    function mint(bytes32 ref, address to, uint256 amount) external onlyRole(MINTER_ROLE) {
        if (amount == 0) revert ZeroAmount();
        if (mintUsed[ref]) revert ReferenceAlreadyUsed(ref);
        mintUsed[ref] = true;
        _mint(to, amount);
        emit Minted(ref, to, amount);
    }

    function burn(bytes32 ref, address from, uint256 amount) external onlyRole(BURNER_ROLE) {
        if (amount == 0) revert ZeroAmount();
        if (burnUsed[ref]) revert ReferenceAlreadyUsed(ref);
        burnUsed[ref] = true;
        _burn(from, amount);
        emit Burned(ref, from, amount);
    }

    function setFrozen(address account, bool isFrozen) external onlyRole(COMPLIANCE_ROLE) {
        frozen[account] = isFrozen;
        emit Frozen(account, isFrozen);
    }

    function pause() external onlyRole(PAUSER_ROLE) {
        _pause();
    }

    function unpause() external onlyRole(PAUSER_ROLE) {
        _unpause();
    }

    /// @dev Every mint, burn and transfer passes through here, so the checks cannot be bypassed.
    function _update(address from, address to, uint256 value) internal override whenNotPaused {
        if (frozen[from]) revert AccountFrozen(from);
        if (frozen[to]) revert AccountFrozen(to);
        super._update(from, to, value);
    }

    function _authorizeUpgrade(address) internal override onlyRole(UPGRADER_ROLE) {}
}
