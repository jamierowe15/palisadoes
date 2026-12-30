// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.core;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/** Fuzzy name screening. Accents, case, word order and small typos must not let a listed name through. */
public final class SanctionsScreen {

    public record Hit(String listedName, double score) {}

    private final List<String> listed;
    private final double threshold;

    public SanctionsScreen(List<String> listed, double threshold) {
        this.listed = List.copyOf(listed);
        this.threshold = threshold;
    }

    public Optional<Hit> check(String name) {
        String wanted = normalize(name);
        return listed.stream()
                .map(entry -> new Hit(entry, similarity(wanted, normalize(entry))))
                .filter(hit -> hit.score() >= threshold)
                .max((a, b) -> Double.compare(a.score(), b.score()));
    }

    static String normalize(String name) {
        String plain = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9 ]", " ");
        return Arrays.stream(plain.trim().split("\\s+")).sorted().collect(Collectors.joining(" "));
    }

    /** 1 minus edit distance over length. */
    static double similarity(String a, String b) {
        int longest = Math.max(a.length(), b.length());
        if (longest == 0) {
            return 0;
        }
        int[] row = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            row[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            int diagonal = row[0];
            row[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int above = row[j];
                int swap = diagonal + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                row[j] = Math.min(swap, Math.min(above, row[j - 1]) + 1);
                diagonal = above;
            }
        }
        return 1.0 - (double) row[b.length()] / longest;
    }
}
