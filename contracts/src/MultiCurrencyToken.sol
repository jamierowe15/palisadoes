// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
pragma solidity ^0.8.28;

import {ERC1155Supply, ERC1155} from "@openzeppelin/contracts/token/ERC1155/extensions/ERC1155Supply.sol";
import {AccessControl} from "@openzeppelin/contracts/access/AccessControl.sol";

/// @title MultiCurrencyToken
/// @notice One contract holding many currencies. The token id is the ISO 4217 numeric code: 124 CAD, 840 USD, 388 JMD.
contract MultiCurrencyToken is ERC1155Supply, AccessControl {
    bytes32 public constant ISSUER_ROLE = keccak256("ISSUER_ROLE");

    mapping(uint256 currency => bool) public enabled;

    error CurrencyDisabled(uint256 currency);

    constructor(address admin) ERC1155("") {
        _grantRole(DEFAULT_ADMIN_ROLE, admin);
    }

    function setCurrency(uint256 currency, bool on) external onlyRole(DEFAULT_ADMIN_ROLE) {
        enabled[currency] = on;
    }

    function issue(address to, uint256[] calldata currencies, uint256[] calldata amounts)
        external
        onlyRole(ISSUER_ROLE)
    {
        for (uint256 i = 0; i < currencies.length; ++i) {
            if (!enabled[currencies[i]]) revert CurrencyDisabled(currencies[i]);
        }
        _mintBatch(to, currencies, amounts, "");
    }

    function withdraw(address from, uint256 currency, uint256 amount) external onlyRole(ISSUER_ROLE) {
        _burn(from, currency, amount);
    }

    function supportsInterface(bytes4 id) public view override(ERC1155, AccessControl) returns (bool) {
        return super.supportsInterface(id);
    }
}
