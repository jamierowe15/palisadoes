// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.core;

import java.util.List;
import java.util.stream.Collectors;

/** One double-entry booking. It cannot exist unless its postings add up to zero in every currency. */
public record JournalEntry(String reference, List<Posting> postings) {

    public record Posting(String account, Money amount) {}

    public JournalEntry {
        postings = List.copyOf(postings);
        if (postings.size() < 2) {
            throw new IllegalArgumentException("A booking needs at least two postings");
        }
        var totals = postings.stream().collect(Collectors.groupingBy(
                p -> p.amount().currency(), Collectors.summingLong(p -> p.amount().minor())));
        totals.forEach((currency, total) -> {
            if (total != 0) {
                throw new IllegalArgumentException("Unbalanced by " + total + " " + currency);
            }
        });
    }

    public static JournalEntry move(String reference, String from, String to, Money amount) {
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("Amount must be positive");
        }
        return new JournalEntry(reference, List.of(new Posting(from, amount.negate()), new Posting(to, amount)));
    }
}
