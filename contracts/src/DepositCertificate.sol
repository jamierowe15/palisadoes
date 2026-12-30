// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
pragma solidity ^0.8.28;

import {ERC721} from "@openzeppelin/contracts/token/ERC721/ERC721.sol";
import {IERC20} from "@openzeppelin/contracts/token/ERC20/IERC20.sol";
import {SafeERC20} from "@openzeppelin/contracts/token/ERC20/utils/SafeERC20.sol";
import {ReentrancyGuard} from "@openzeppelin/contracts/utils/ReentrancyGuard.sol";

/// @title DepositCertificate
/// @notice Locks deposit tokens for a fixed term. Each certificate is a unique ERC-721, and whoever
///         holds it at maturity collects the principal.
contract DepositCertificate is ERC721, ReentrancyGuard {
    using SafeERC20 for IERC20;

    struct Term {
        uint256 principal;
        uint64 maturity;
    }

    IERC20 public immutable token;
    uint256 public nextId = 1;
    mapping(uint256 id => Term) public terms;

    event Opened(uint256 indexed id, address indexed holder, uint256 principal, uint64 maturity);
    event Redeemed(uint256 indexed id, address indexed holder, uint256 principal);

    error NotHolder();
    error NotMatured(uint64 maturity);
    error BadTerm();

    constructor(IERC20 token_) ERC721("Palisadoes Certificate", "pCERT") {
        token = token_;
    }

    function open(uint256 principal, uint64 termSeconds) external nonReentrant returns (uint256 id) {
        if (principal == 0 || termSeconds == 0) revert BadTerm();
        id = nextId++;
        uint64 maturity = uint64(block.timestamp) + termSeconds;
        terms[id] = Term(principal, maturity);
        emit Opened(id, msg.sender, principal, maturity);
        token.safeTransferFrom(msg.sender, address(this), principal);
        // Calls the receiver, so it comes last and behind the reentrancy guard.
        _safeMint(msg.sender, id);
    }

    function redeem(uint256 id) external nonReentrant {
        if (ownerOf(id) != msg.sender) revert NotHolder();
        Term memory term = terms[id];
        if (block.timestamp < term.maturity) revert NotMatured(term.maturity);
        delete terms[id];
        _burn(id);
        emit Redeemed(id, msg.sender, term.principal);
        token.safeTransfer(msg.sender, term.principal);
    }
}
