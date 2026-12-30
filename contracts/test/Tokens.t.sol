// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
pragma solidity ^0.8.28;

import {Test} from "forge-std/Test.sol";
import {ERC1967Proxy} from "@openzeppelin/contracts/proxy/ERC1967/ERC1967Proxy.sol";
import {IAccessControl} from "@openzeppelin/contracts/access/IAccessControl.sol";
import {PausableUpgradeable} from "@openzeppelin/contracts-upgradeable/utils/PausableUpgradeable.sol";
import {Initializable} from "@openzeppelin/contracts-upgradeable/proxy/utils/Initializable.sol";
import {ReentrancyGuard} from "@openzeppelin/contracts/utils/ReentrancyGuard.sol";
import {IERC721Receiver} from "@openzeppelin/contracts/token/ERC721/IERC721Receiver.sol";
import {DepositToken} from "../src/DepositToken.sol";
import {DepositCertificate} from "../src/DepositCertificate.sol";
import {MultiCurrencyToken} from "../src/MultiCurrencyToken.sol";
import {DocumentAnchor} from "../src/DocumentAnchor.sol";

contract DepositTokenV2 is DepositToken {
    function version() external pure returns (uint256) {
        return 2;
    }
}

/// Tries to open a second certificate from inside the ERC-721 receive hook.
contract ReentrantHolder is IERC721Receiver {
    DepositCertificate private immutable CERTIFICATE;

    constructor(DepositCertificate certificate, DepositToken token) {
        CERTIFICATE = certificate;
        token.approve(address(certificate), type(uint256).max);
    }

    function attack() external {
        CERTIFICATE.open(100, 1 days);
    }

    function onERC721Received(address, address, uint256, bytes calldata) external returns (bytes4) {
        CERTIFICATE.open(100, 1 days);
        return this.onERC721Received.selector;
    }
}

abstract contract TokenFixture is Test {
    DepositToken internal token;
    address internal admin = makeAddr("admin");
    address internal bank = makeAddr("bank");
    address internal nadia = makeAddr("nadia");
    address internal omar = makeAddr("omar");

    function deployToken() internal {
        token = DepositToken(address(new ERC1967Proxy(address(new DepositToken()), abi.encodeCall(DepositToken.initialize, (admin)))));
        vm.startPrank(admin);
        token.grantRole(token.MINTER_ROLE(), bank);
        token.grantRole(token.BURNER_ROLE(), bank);
        token.grantRole(token.PAUSER_ROLE(), bank);
        token.grantRole(token.COMPLIANCE_ROLE(), bank);
        token.grantRole(token.UPGRADER_ROLE(), admin);
        vm.stopPrank();
    }
}

contract DepositTokenTest is TokenFixture {
    function setUp() public {
        deployToken();
    }

    function test_mintTransferBurnLifecycle() public {
        vm.expectEmit(true, true, false, true, address(token));
        emit DepositToken.Minted("p1", nadia, 10_000);
        vm.prank(bank);
        token.mint("p1", nadia, 10_000);
        vm.prank(nadia);
        token.transfer(omar, 2_500);
        vm.prank(bank);
        token.burn("r1", omar, 2_500);
        assertEq(token.balanceOf(nadia), 7_500);
        assertEq(token.totalSupply(), 7_500);
    }

    function test_samePaymentReferenceCannotMintTwice() public {
        vm.startPrank(bank);
        token.mint("p1", nadia, 100);
        vm.expectRevert(abi.encodeWithSelector(DepositToken.ReferenceAlreadyUsed.selector, bytes32("p1")));
        token.mint("p1", nadia, 100);
    }

    function test_sameReferenceCannotBurnTwice() public {
        vm.startPrank(bank);
        token.mint("p1", nadia, 100);
        token.burn("r1", nadia, 40);
        vm.expectRevert(abi.encodeWithSelector(DepositToken.ReferenceAlreadyUsed.selector, bytes32("r1")));
        token.burn("r1", nadia, 40);
    }

    function testFuzz_onlyMinterCanMint(address stranger) public {
        vm.assume(stranger != bank);
        bytes32 role = token.MINTER_ROLE();
        vm.expectRevert(abi.encodeWithSelector(IAccessControl.AccessControlUnauthorizedAccount.selector, stranger, role));
        vm.prank(stranger);
        token.mint("p1", stranger, 1);
    }

    function test_frozenAccountCannotSendOrReceive() public {
        vm.startPrank(bank);
        token.mint("p1", nadia, 100);
        token.mint("p2", omar, 100);
        token.setFrozen(nadia, true);
        vm.stopPrank();
        vm.expectRevert(abi.encodeWithSelector(DepositToken.AccountFrozen.selector, nadia));
        vm.prank(nadia);
        token.transfer(omar, 1);
        vm.expectRevert(abi.encodeWithSelector(DepositToken.AccountFrozen.selector, nadia));
        vm.prank(omar);
        token.transfer(nadia, 1);
    }

    function test_pauseStopsEverything() public {
        vm.startPrank(bank);
        token.pause();
        vm.expectRevert(PausableUpgradeable.EnforcedPause.selector);
        token.mint("p1", nadia, 100);
    }

    function test_upgradeKeepsBalancesAndNeedsRole() public {
        vm.prank(bank);
        token.mint("p1", nadia, 100);
        address v2 = address(new DepositTokenV2());
        vm.prank(bank);
        vm.expectRevert();
        token.upgradeToAndCall(v2, "");
        vm.prank(admin);
        token.upgradeToAndCall(v2, "");
        assertEq(DepositTokenV2(address(token)).version(), 2);
        assertEq(token.balanceOf(nadia), 100);
        assertTrue(token.mintUsed("p1"));
    }

    function test_cannotInitializeTwiceOrTouchImplementation() public {
        vm.expectRevert(Initializable.InvalidInitialization.selector);
        token.initialize(nadia);
        DepositToken bare = new DepositToken();
        vm.expectRevert(Initializable.InvalidInitialization.selector);
        bare.initialize(nadia);
    }

    function test_permitSignatureCannotBeReplayed() public {
        (address signer, uint256 key) = makeAddrAndKey("signer");
        bytes32 digest = keccak256(
            abi.encodePacked(
                "\x19\x01",
                token.DOMAIN_SEPARATOR(),
                keccak256(
                    abi.encode(
                        keccak256("Permit(address owner,address spender,uint256 value,uint256 nonce,uint256 deadline)"),
                        signer, omar, 50, 0, block.timestamp
                    )
                )
            )
        );
        (uint8 v, bytes32 r, bytes32 s) = vm.sign(key, digest);
        token.permit(signer, omar, 50, block.timestamp, v, r, s);
        assertEq(token.allowance(signer, omar), 50);
        vm.expectRevert();
        token.permit(signer, omar, 50, block.timestamp, v, r, s);
    }
}

contract OtherTokensTest is TokenFixture {
    DepositCertificate private certificate;
    MultiCurrencyToken private multi;

    function setUp() public {
        deployToken();
        certificate = new DepositCertificate(token);
        multi = new MultiCurrencyToken(admin);
        vm.startPrank(admin);
        multi.grantRole(multi.ISSUER_ROLE(), bank);
        multi.setCurrency(124, true);
        multi.setCurrency(388, true);
        vm.stopPrank();
        vm.prank(bank);
        token.mint("p1", nadia, 1_000);
        vm.prank(nadia);
        token.approve(address(certificate), 1_000);
    }

    function test_certificatePaysWhoeverHoldsItAtMaturity() public {
        vm.startPrank(nadia);
        uint256 id = certificate.open(1_000, 30 days);
        vm.expectRevert();
        certificate.redeem(id);
        certificate.transferFrom(nadia, omar, id);
        vm.stopPrank();
        skip(30 days);
        vm.prank(omar);
        certificate.redeem(id);
        assertEq(token.balanceOf(omar), 1_000);
        assertEq(token.balanceOf(address(certificate)), 0);
    }

    function test_reentrantOpenIsBlocked() public {
        ReentrantHolder attacker = new ReentrantHolder(certificate, token);
        vm.prank(bank);
        token.mint("p2", address(attacker), 1_000);
        vm.expectRevert(ReentrancyGuard.ReentrancyGuardReentrantCall.selector);
        attacker.attack();
    }

    function test_multiCurrencyBatchIssueAndWithdraw() public {
        uint256[] memory ids = new uint256[](2);
        uint256[] memory amounts = new uint256[](2);
        (ids[0], ids[1], amounts[0], amounts[1]) = (124, 388, 500, 9_000);
        vm.startPrank(bank);
        multi.issue(nadia, ids, amounts);
        multi.withdraw(nadia, 388, 4_000);
        assertEq(multi.totalSupply(124), 500);
        assertEq(multi.balanceOf(nadia, 388), 5_000);
        ids[0] = 840;
        vm.expectRevert(abi.encodeWithSelector(MultiCurrencyToken.CurrencyDisabled.selector, 840));
        multi.issue(nadia, ids, amounts);
    }

    function testFuzz_privateDocumentProof(bytes calldata document, bytes32 salt, bytes32 wrongSalt) public {
        vm.assume(salt != wrongSalt);
        DocumentAnchor anchor = new DocumentAnchor();
        anchor.anchor(keccak256(abi.encode(salt, keccak256(document))));
        assertTrue(anchor.verify(document, salt));
        assertFalse(anchor.verify(document, wrongSalt));
    }
}

/// Drives the token with random valid and invalid actions, and keeps its own books beside it.
contract TokenHandler is Test {
    DepositToken private immutable TOKEN;
    address private immutable BANK;
    address[3] private holders = [address(0xA1), address(0xB2), address(0xC3)];
    uint256 public minted;
    uint256 public burned;

    constructor(DepositToken token, address bank) {
        TOKEN = token;
        BANK = bank;
    }

    function mint(uint8 ref, uint256 who, uint96 amount) external {
        vm.prank(BANK);
        TOKEN.mint(bytes32(uint256(ref)), holders[who % 3], amount);
        minted += amount;
    }

    function burn(uint8 ref, uint256 who, uint96 amount) external {
        address from = holders[who % 3];
        uint256 value = bound(amount, 0, TOKEN.balanceOf(from));
        vm.prank(BANK);
        TOKEN.burn(bytes32(uint256(ref)), from, value);
        burned += value;
    }

    function transfer(uint256 from, uint256 to, uint96 amount) external {
        vm.prank(holders[from % 3]);
        TOKEN.transfer(holders[to % 3], amount);
    }

    function sumOfBalances() external view returns (uint256 sum) {
        for (uint256 i = 0; i < 3; ++i) sum += TOKEN.balanceOf(holders[i]);
    }
}

contract DepositTokenInvariants is TokenFixture {
    TokenHandler private handler;

    function setUp() public {
        deployToken();
        handler = new TokenHandler(token, bank);
        targetContract(address(handler));
    }

    function invariant_supplyIsMintedMinusBurned() public view {
        assertEq(token.totalSupply(), handler.minted() - handler.burned());
    }

    function invariant_balancesAddUpToSupply() public view {
        assertEq(token.totalSupply(), handler.sumOfBalances());
    }
}
