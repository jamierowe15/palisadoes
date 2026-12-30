// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.OptionalInt;

/** Tamper-evident log: each line carries the hash of the line before, so editing or removing one breaks the chain. */
public final class AuditLog {

    public static final String GENESIS = "0".repeat(64);

    public record Line(Instant at, String actor, String action, String previousHash, String hash) {}

    private AuditLog() {}

    public static Line next(String previousHash, Instant at, String actor, String action) {
        return new Line(at, actor, action, previousHash, hash(previousHash, at, actor, action));
    }

    /** Index of the first line that does not fit, or empty when the log is intact. */
    public static OptionalInt firstBreak(List<Line> lines) {
        String expected = GENESIS;
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            if (!line.previousHash().equals(expected)
                    || !line.hash().equals(hash(expected, line.at(), line.actor(), line.action()))) {
                return OptionalInt.of(i);
            }
            expected = line.hash();
        }
        return OptionalInt.empty();
    }

    private static String hash(String previous, Instant at, String actor, String action) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String part : List.of(previous, at.toString(), actor, action)) {
                byte[] bytes = part.getBytes(StandardCharsets.UTF_8);
                // The length goes first, so "ab"+"c" and "a"+"bc" cannot collide.
                digest.update((bytes.length + ":").getBytes(StandardCharsets.UTF_8));
                digest.update(bytes);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
