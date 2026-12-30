// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.ledger;

import ca.palisadoes.core.Money;
import ca.palisadoes.starter.ErrorResponses.Refused;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.security.Principal;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class LedgerController {

    record OpenAccount(@NotBlank String owner, @Pattern(regexp = "0x[0-9a-fA-F]{40}") @NotNull String wallet,
                       @Positive long deposit) {}

    record Movement(@NotBlank String account, @Positive long amount) {}

    private final LedgerService ledger;
    private final AuditTrail audit;

    LedgerController(LedgerService ledger, AuditTrail audit) {
        this.ledger = ledger;
        this.audit = audit;
    }

    @PutMapping("/accounts/{id}")
    Account open(@PathVariable String id, @Valid @RequestBody OpenAccount body, Principal who) {
        return audited(who, "open " + id, () -> ledger.open(id, body.owner(), body.wallet(), Money.cad(body.deposit())));
    }

    @GetMapping("/accounts/{id}")
    Account account(@PathVariable String id) {
        return ledger.account(id);
    }

    @PostMapping("/accounts/{id}/close")
    void close(@PathVariable String id, Principal who) {
        audited(who, "close " + id, () -> {
            ledger.close(id);
            return null;
        });
    }

    /** PUT, because the caller names the hold: sending it twice means the same as once. */
    @PutMapping("/holds/{ref}")
    void hold(@PathVariable String ref, @Valid @RequestBody Movement body, Principal who) {
        audited(who, "hold " + ref + " " + body.amount(), () -> {
            ledger.hold(ref, body.account(), Money.cad(body.amount()));
            return null;
        });
    }

    @PutMapping("/holds/{ref}/settlement")
    void settle(@PathVariable String ref, @Valid @RequestBody Movement body, Principal who) {
        audited(who, "settle " + ref, () -> {
            ledger.settle(ref, Money.cad(body.amount()));
            return null;
        });
    }

    @PutMapping("/holds/{ref}/release")
    void release(@PathVariable String ref, @Valid @RequestBody Movement body, Principal who) {
        audited(who, "release " + ref, () -> {
            ledger.release(ref, body.account(), Money.cad(body.amount()));
            return null;
        });
    }

    @PutMapping("/redemptions/{id}")
    LedgerService.Redemption redeem(@PathVariable String id, @Valid @RequestBody Movement body, Principal who) {
        return audited(who, "redeem " + id + " " + body.amount(),
                () -> ledger.redeem(id, body.account(), Money.cad(body.amount())));
    }

    @GetMapping("/redemptions/{id}")
    LedgerService.Redemption redemption(@PathVariable String id) {
        return ledger.redemption(id);
    }

    @GetMapping("/settlements")
    Map<String, Money> settlements() {
        return ledger.settled();
    }

    @GetMapping("/audit")
    Map<String, Object> audit() {
        var broken = audit.firstBreak();
        return broken.isPresent() ? Map.of("intact", false, "firstBreak", broken.getAsInt()) : Map.of("intact", true);
    }

    private <T> T audited(Principal who, String action, Supplier<T> work) {
        try {
            T result = work.get();
            audit.record(who.getName(), action + ": done");
            return result;
        } catch (Refused e) {
            audit.record(who.getName(), action + ": refused, " + e.getMessage());
            throw e;
        }
    }
}
