// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

class NonceManagerTest {

    @Test
    void tenThousandVirtualThreadsGetNoGapAndNoDuplicate() {
        var manager = new NonceManager(() -> 7);
        var seen = ConcurrentHashMap.<Long>newKeySet();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 10_000; i++) {
                executor.submit(() -> assertTrue(seen.add(manager.take())));
            }
        }
        assertEquals(10_000, seen.size());
        assertTrue(seen.contains(7L) && seen.contains(10_006L));
    }

    @Test
    void unusedNonceIsReusedFirst() {
        var manager = new NonceManager(() -> 0);
        manager.take();
        long second = manager.take();
        manager.take();
        manager.giveBack(second);
        assertThrows(IllegalArgumentException.class, () -> manager.giveBack(second));
        assertEquals(second, manager.take());
        assertEquals(3, manager.take());
    }
}
