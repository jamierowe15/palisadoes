// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.core;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZonedDateTime;

/** Simplified stand-ins for payment rails: when money sent now would settle, and the largest single payment. */
public enum PaymentRail {
    /** Around the clock, final in seconds. Modelled on real-time rails such as RTR and FedNow. */
    REAL_TIME(true, null, Money.cad(1_000_000_00)),
    /** Same-day high value, business hours. Modelled on wires. */
    WIRE(false, LocalTime.of(17, 30), Money.cad(Long.MAX_VALUE)),
    /** Next-business-day batch files. Modelled on EFT and ACH. */
    BATCH(false, LocalTime.of(15, 0), Money.cad(50_000_000_00L));

    private final boolean alwaysOpen;
    private final LocalTime cutoff;
    private final Money limit;

    PaymentRail(boolean alwaysOpen, LocalTime cutoff, Money limit) {
        this.alwaysOpen = alwaysOpen;
        this.cutoff = cutoff;
        this.limit = limit;
    }

    public boolean accepts(Money amount) {
        return amount.isPositive() && amount.compareTo(limit) <= 0;
    }

    public ZonedDateTime settlesAt(ZonedDateTime sent) {
        if (alwaysOpen) {
            return sent.plusSeconds(5);
        }
        ZonedDateTime day = sent;
        if (isWeekend(day) || day.toLocalTime().isAfter(cutoff)) {
            day = nextBusinessDay(day);
        }
        return this == BATCH ? nextBusinessDay(day).with(LocalTime.of(9, 0)) : day.with(cutoff);
    }

    private static ZonedDateTime nextBusinessDay(ZonedDateTime from) {
        ZonedDateTime day = from.plusDays(1);
        while (isWeekend(day)) {
            day = day.plusDays(1);
        }
        return day;
    }

    private static boolean isWeekend(ZonedDateTime day) {
        return day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY;
    }
}
