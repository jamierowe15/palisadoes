// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.core;

/**
 * Every state a payment can be in. The interface is sealed, so the switch below has no default branch:
 * adding a state without deciding what may follow it is a compile error, not a production surprise.
 */
public sealed interface PaymentState {

    record Received() implements PaymentState {}
    record Rejected(String reason) implements PaymentState {}
    record Held() implements PaymentState {}
    record Minted(String txHash) implements PaymentState {}
    record Settled(String txHash) implements PaymentState {}
    record Released(String reason) implements PaymentState {}

    default boolean canBecome(PaymentState next) {
        return switch (this) {
            case Received() -> next instanceof Held || next instanceof Rejected;
            case Held() -> next instanceof Minted || next instanceof Released;
            // Tokens exist, so money can only go forward. Releasing the hold now would double it.
            case Minted(var hash) -> next instanceof Settled(var settled) && settled.equals(hash);
            case Rejected(var reason) -> false;
            case Settled(var hash) -> false;
            case Released(var reason) -> false;
        };
    }
}
