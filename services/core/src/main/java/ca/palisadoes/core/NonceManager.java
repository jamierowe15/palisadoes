// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.core;

import java.util.TreeSet;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.LongSupplier;

/**
 * Hands out blockchain transaction numbers. The chain runs one sender's transactions strictly in order, so a
 * gap blocks everything behind it and a duplicate replaces another payment.
 *
 * <p>Uses ReentrantLock, not synchronized: on Java 21 a virtual thread that blocks inside synchronized pins
 * its carrier thread.
 */
public final class NonceManager {

    private final ReentrantLock lock = new ReentrantLock(true);
    private final TreeSet<Long> returned = new TreeSet<>();
    private final LongSupplier chainNonce;
    private long next = -1;

    public NonceManager(LongSupplier chainNonce) {
        this.chainNonce = chainNonce;
    }

    public long take() {
        lock.lock();
        try {
            if (next < 0) {
                next = chainNonce.getAsLong();
            }
            Long gap = returned.pollFirst();
            return gap != null ? gap : next++;
        } finally {
            lock.unlock();
        }
    }

    /** Only for a transaction that certainly never reached the network. If unsure, rebroadcast the same one. */
    public void giveBack(long nonce) {
        lock.lock();
        try {
            if (nonce >= next || !returned.add(nonce)) {
                throw new IllegalArgumentException("Nonce " + nonce + " was not in use");
            }
        } finally {
            lock.unlock();
        }
    }

    /** After a restart or a chain reorganization, trust the chain again. */
    public void resync() {
        lock.lock();
        try {
            returned.clear();
            next = -1;
        } finally {
            lock.unlock();
        }
    }
}
