// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
import java.util.HashMap;
import java.util.Map;

/** Keeps about 200 MB alive while making garbage, so a collector has real work to do. */
public class GcLoad {
    public static void main(String[] args) {
        Map<Integer, byte[]> live = new HashMap<>();
        for (int i = 0; i < 3_000_000; i++) {
            live.put(i % 200_000, new byte[1_000]);
        }
        if (live.size() != 200_000) {
            throw new AssertionError();
        }
    }
}
