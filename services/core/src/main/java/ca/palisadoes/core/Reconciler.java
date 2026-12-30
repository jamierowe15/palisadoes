// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Three-way check: what the bank ledger settled, what the chain minted, and what the payment statement says. */
public final class Reconciler {

    public enum Kind { MISSING_ON_CHAIN, MISSING_IN_LEDGER, MISSING_ON_STATEMENT, AMOUNT_DIFFERS }

    public record Break(String reference, Kind kind, String detail) {}

    private Reconciler() {}

    public static List<Break> compare(Map<String, Money> ledger, Map<String, Money> chain, Map<String, Money> statement) {
        var references = new TreeSet<>(ledger.keySet());
        references.addAll(chain.keySet());
        references.addAll(statement.keySet());

        List<Break> breaks = new ArrayList<>();
        for (String ref : references) {
            Money booked = ledger.get(ref);
            Money minted = chain.get(ref);
            Money stated = statement.get(ref);
            if (booked == null) {
                breaks.add(new Break(ref, Kind.MISSING_IN_LEDGER, "tokens or cash moved with no booking"));
                continue;
            }
            if (minted == null) {
                breaks.add(new Break(ref, Kind.MISSING_ON_CHAIN, "booked " + booked.toDecimal()));
            }
            if (stated == null) {
                breaks.add(new Break(ref, Kind.MISSING_ON_STATEMENT, "booked " + booked.toDecimal()));
            }
            if (minted != null && !minted.equals(booked) || stated != null && !stated.equals(booked)) {
                breaks.add(new Break(ref, Kind.AMOUNT_DIFFERS,
                        "ledger " + show(booked) + ", chain " + show(minted) + ", statement " + show(stated)));
            }
        }
        return breaks;
    }

    private static String show(Money money) {
        return money == null ? "none" : money.toDecimal();
    }
}
