// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.payments;

import ca.palisadoes.core.Iso20022;
import ca.palisadoes.core.Money;
import ca.palisadoes.core.Reconciler;
import ca.palisadoes.payments.MintWorkflow.Progress;
import ca.palisadoes.payments.MintWorkflow.Request;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PaymentsController {

    record NewPayment(@NotBlank String account, @NotBlank String customer,
                      @NotNull @Pattern(regexp = "0x[0-9a-fA-F]{40}") String wallet, @Positive long amount) {}

    private final Payments payments;
    private final ServiceClient services;

    PaymentsController(Payments payments, ServiceClient services) {
        this.payments = payments;
        this.services = services;
    }

    @PostMapping("/payments")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @RateLimiter(name = "submissions")
    public Progress submit(@RequestHeader("Idempotency-Key") String key, @Valid @RequestBody NewPayment body, Principal who) {
        return payments.submit(new Request(key, body.account(), body.customer(), body.wallet(), body.amount(), who.getName()));
    }

    @GetMapping("/payments/{id}")
    public Progress payment(@PathVariable String id) {
        return payments.progress(id);
    }

    @PostMapping("/payments/{id}/approval")
    public void approve(@PathVariable String id, Principal who) {
        payments.approve(id, who.getName());
    }

    /** Takes a camt.053 statement and compares it with the ledger and the chain. */
    @PostMapping(path = "/reconciliations", consumes = "application/xml")
    public List<Reconciler.Break> reconcile(@RequestBody String camt053) {
        Map<String, Money> statement = Iso20022.parseCamt053(camt053).stream()
                .collect(Collectors.toMap(Iso20022.StatementLine::endToEndId, Iso20022.StatementLine::amount, Money::plus));
        Map<String, Money> chain = services.mintedOnChain().entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> Money.cad(e.getValue())));
        return Reconciler.compare(services.settledInLedger(), chain, statement);
    }

    /** Shedding load early keeps the payments already accepted moving. */
    @ExceptionHandler
    public ResponseEntity<Void> tooMany(RequestNotPermitted e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, "1").build();
    }
}
