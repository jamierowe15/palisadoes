// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
pragma solidity ^0.8.28;

import {ERC1967Proxy} from "@openzeppelin/contracts/proxy/ERC1967/ERC1967Proxy.sol";

/// @notice The permanent address customers use. The logic behind it can be upgraded.
contract TokenProxy is ERC1967Proxy {
    constructor(address implementation, bytes memory init) ERC1967Proxy(implementation, init) {}
}
