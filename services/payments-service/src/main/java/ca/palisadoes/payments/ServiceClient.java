// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.payments;

import ca.palisadoes.core.Money;
import ca.palisadoes.starter.PlatformAutoConfiguration.ServiceClients;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Calls the ledger and the chain gateway. Each has its own bulkhead and circuit breaker, so a slow chain cannot
 * use up the threads that ledger calls need. There are no retries here: Temporal retries, and two layers of
 * retries multiply.
 */
@Component
public class ServiceClient {

    /** The other service understood and said no. Asking again will not change its mind. */
    public static class Rejected extends RuntimeException {
        public Rejected(String reason) {
            super(reason);
        }
    }

    public record MintStatus(String status, String txHash) {}

    private final RestClient ledger;
    private final RestClient chain;
    private final CircuitBreakerRegistry breakers;
    private final BulkheadRegistry bulkheads;

    public ServiceClient(ServiceClients clients, PaymentsApplication.Settings settings,
                         CircuitBreakerRegistry breakers, BulkheadRegistry bulkheads) {
        this.ledger = clients.to(settings.ledgerUrl());
        this.chain = clients.to(settings.chainUrl());
        this.breakers = breakers;
        this.bulkheads = bulkheads;
    }

    public void hold(String ref, String account, long amount) {
        put("ledger", ledger, "/holds/{ref}", ref, Map.of("account", account, "amount", amount));
    }

    public void settle(String ref, String account, long amount) {
        put("ledger", ledger, "/holds/{ref}/settlement", ref, Map.of("account", account, "amount", amount));
    }

    public void release(String ref, String account, long amount) {
        put("ledger", ledger, "/holds/{ref}/release", ref, Map.of("account", account, "amount", amount));
    }

    public void mint(String ref, String wallet, long amount) {
        put("chain", chain, "/mints/{ref}", ref, Map.of("wallet", wallet, "amount", amount));
    }

    public MintStatus mintStatus(String ref) {
        return guarded("chain", () -> read(chain.get().uri("/mints/{ref}", ref)).body(MintStatus.class));
    }

    public Map<String, Money> settledInLedger() {
        return guarded("ledger", () -> read(ledger.get().uri("/settlements")).body(new ParameterizedTypeReference<>() {}));
    }

    public Map<String, Long> mintedOnChain() {
        return guarded("chain", () -> read(chain.get().uri("/mints")).body(new ParameterizedTypeReference<>() {}));
    }

    private void put(String name, RestClient client, String path, String ref, Map<String, ?> body) {
        guarded(name, () -> read(client.put().uri(path, ref).contentType(MediaType.APPLICATION_JSON).body(body))
                .toBodilessEntity());
    }

    private static RestClient.ResponseSpec read(RestClient.RequestHeadersSpec<?> request) {
        return request.retrieve().onStatus(HttpStatusCode::is4xxClientError, (sent, response) -> {
            throw new Rejected(response.getStatusCode() + " " + new String(response.getBody().readAllBytes()));
        });
    }

    private <T> T guarded(String name, Supplier<T> call) {
        // The bulkhead is outside: being turned away for lack of room says nothing about the other service's health.
        return bulkheads.bulkhead(name).executeSupplier(() -> breakers.circuitBreaker(name).executeSupplier(call));
    }
}
