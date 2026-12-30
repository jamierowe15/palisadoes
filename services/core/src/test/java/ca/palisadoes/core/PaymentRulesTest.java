// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.core;

import static org.junit.jupiter.api.Assertions.*;

import ca.palisadoes.core.JournalEntry.Posting;
import ca.palisadoes.core.PaymentState.*;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PaymentRulesTest {

    static final String PACS008 = """
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:pacs.008.001.08"><FIToFICstmrCdtTrf>
              <GrpHdr><MsgId>MSG-1</MsgId></GrpHdr>
              <CdtTrfTxInf>
                <PmtId><EndToEndId>E2E-1</EndToEndId></PmtId>
                <IntrBkSttlmAmt Ccy="CAD">125.50</IntrBkSttlmAmt>
                <Dbtr><Nm>Nadia Brown</Nm></Dbtr><DbtrAcct><Id><Othr><Id>ACC-NADIA</Id></Othr></Id></DbtrAcct>
                <Cdtr><Nm>Omar Reid</Nm></Cdtr><CdtrAcct><Id><Othr><Id>ACC-OMAR</Id></Othr></Id></CdtrAcct>
              </CdtTrfTxInf></FIToFICstmrCdtTrf></Document>""";

    @Test
    void moneyIsExactAndRefusesHiddenRounding() {
        assertEquals(12550, Money.parse("125.50", "CAD").minor());
        assertEquals("0.05", Money.cad(5).toDecimal());
        assertThrows(ArithmeticException.class, () -> Money.parse("1.005", "CAD"));
        assertThrows(ArithmeticException.class, () -> Money.cad(Long.MAX_VALUE).plus(Money.cad(1)));
        assertThrows(IllegalArgumentException.class, () -> Money.cad(1).plus(new Money(1, "USD")));
    }

    @Test
    void unbalancedBookingCannotExist() {
        assertThrows(IllegalArgumentException.class, () -> new JournalEntry("x",
                List.of(new Posting("a", Money.cad(-100)), new Posting("b", Money.cad(99)))));
        // Totals to zero overall, but not within each currency.
        assertThrows(IllegalArgumentException.class, () -> new JournalEntry("x",
                List.of(new Posting("a", Money.cad(-100)), new Posting("b", new Money(100, "USD")))));
        assertEquals(2, JournalEntry.move("x", "a", "b", Money.cad(1)).postings().size());
    }

    @Test
    void mintedMoneyCanOnlyGoForward() {
        assertTrue(new Held().canBecome(new Released("chain down")));
        assertFalse(new Minted("0x1").canBecome(new Released("too late")));
        assertTrue(new Minted("0x1").canBecome(new Settled("0x1")));
        assertFalse(new Minted("0x1").canBecome(new Settled("0x2")));
        assertFalse(new Settled("0x1").canBecome(new Held()));
    }

    @Test
    void pacs008RoundTrip() {
        var transfer = Iso20022.parsePacs008(PACS008);
        assertEquals(new Iso20022.CreditTransfer("MSG-1", "E2E-1", Money.cad(12550),
                "Nadia Brown", "ACC-NADIA", "Omar Reid", "ACC-OMAR"), transfer);
        String status = Iso20022.pacs002("MSG-1", "E2E-1", false, "limit < amount & closed");
        assertTrue(status.contains("RJCT") && status.contains("limit &lt; amount &amp; closed"));
    }

    @Test
    void hostileOrBrokenMessagesAreRefused() {
        String attack = "<!DOCTYPE d [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><Document>&x;</Document>";
        assertThrows(Iso20022.InvalidMessage.class, () -> Iso20022.parsePacs008(attack));
        assertThrows(Iso20022.InvalidMessage.class, () -> Iso20022.parsePacs008("not xml"));
        assertThrows(Iso20022.InvalidMessage.class,
                () -> Iso20022.parsePacs008(PACS008.replace("E2E-1", "")));
    }

    @Test
    void statementDebitsAreNegative() {
        var lines = Iso20022.parseCamt053("""
                <Document><Ntry><Amt Ccy="CAD">10.00</Amt><CdtDbtInd>CRDT</CdtDbtInd><EndToEndId>A</EndToEndId></Ntry>
                <Ntry><Amt Ccy="CAD">4.00</Amt><CdtDbtInd>DBIT</CdtDbtInd><EndToEndId>B</EndToEndId></Ntry></Document>""");
        assertEquals(List.of(1000L, -400L), lines.stream().map(l -> l.amount().minor()).toList());
    }

    @Test
    void screeningCatchesDisguisesButNotStrangers() {
        var screen = new SanctionsScreen(List.of("Viktor Blackwater", "Crimson Harbour Trading"), 0.85);
        assertTrue(screen.check("BLACKWATER, Víktor").isPresent());
        assertTrue(screen.check("Victor Blackwater").isPresent());
        assertTrue(screen.check("Nadia Brown").isEmpty());
        assertTrue(screen.check("").isEmpty());
    }

    @Test
    void auditLogShowsWhereItWasChanged() {
        var lines = new ArrayList<AuditLog.Line>();
        String previous = AuditLog.GENESIS;
        for (int i = 0; i < 5; i++) {
            var line = AuditLog.next(previous, Instant.ofEpochSecond(i), "teller", "action " + i);
            lines.add(line);
            previous = line.hash();
        }
        assertTrue(AuditLog.firstBreak(lines).isEmpty());
        var original = lines.get(2);
        lines.set(2, new AuditLog.Line(original.at(), "teller", "edited", original.previousHash(), original.hash()));
        assertEquals(2, AuditLog.firstBreak(lines).getAsInt());
    }

    @Test
    void railsRespectCutoffsAndWeekends() {
        var friday = ZonedDateTime.parse("2027-01-15T16:00:00-05:00[America/Toronto]");
        assertEquals("2027-01-15T16:00:05", PaymentRail.REAL_TIME.settlesAt(friday).toLocalDateTime().toString());
        assertEquals("2027-01-15T17:30", PaymentRail.WIRE.settlesAt(friday).toLocalDateTime().toString());
        // After the 15:00 cutoff: joins Monday's file, settles Tuesday.
        assertEquals("2027-01-19T09:00", PaymentRail.BATCH.settlesAt(friday).toLocalDateTime().toString());
        assertFalse(PaymentRail.REAL_TIME.accepts(Money.cad(1_000_000_01)));
    }

    @Test
    void reconciliationNamesEveryKindOfBreak() {
        var breaks = Reconciler.compare(
                Map.of("ok", Money.cad(1), "noChain", Money.cad(2), "noStatement", Money.cad(3), "wrong", Money.cad(4)),
                Map.of("ok", Money.cad(1), "noStatement", Money.cad(3), "wrong", Money.cad(40), "ghost", Money.cad(9)),
                Map.of("ok", Money.cad(1), "noChain", Money.cad(2), "wrong", Money.cad(4)));
        assertEquals(List.of("ghost MISSING_IN_LEDGER", "noChain MISSING_ON_CHAIN",
                        "noStatement MISSING_ON_STATEMENT", "wrong AMOUNT_DIFFERS"),
                breaks.stream().map(b -> b.reference() + " " + b.kind()).toList());
    }
}
