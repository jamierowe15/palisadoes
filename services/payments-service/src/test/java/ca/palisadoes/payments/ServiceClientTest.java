// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.payments;

import static org.junit.jupiter.api.Assertions.*;

import ca.palisadoes.payments.ServiceClient.Rejected;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.bulkhead.BulkheadConfig;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class ServiceClientTest {

    HttpServer server;
    ServiceClient client;
    final AtomicInteger hits = new AtomicInteger();
    volatile int status = 200;
    volatile CountDownLatch gate = new CountDownLatch(0);
    volatile String lastMethod;
    volatile String lastPath;
    volatile String lastBody;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", exchange -> {
            hits.incrementAndGet();
            lastMethod = exchange.getRequestMethod();
            lastPath = exchange.getRequestURI().getPath();
            lastBody = new String(exchange.getRequestBody().readAllBytes());
            try {
                gate.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        var breakers = CircuitBreakerRegistry.of(CircuitBreakerConfig.custom().slidingWindowSize(4)
                .minimumNumberOfCalls(4).waitDurationInOpenState(Duration.ofMinutes(1)).ignoreExceptions(Rejected.class).build());
        var bulkheads = BulkheadRegistry.of(BulkheadConfig.custom().maxConcurrentCalls(2).maxWaitDuration(Duration.ZERO).build());
        client = new ServiceClient(base -> RestClient.create(base),
                new PaymentsApplication.Settings(url, url, 1, List.of()), breakers, bulkheads);
    }

    @AfterEach
    void stop() {
        gate.countDown();
        server.stop(0);
    }

    @Test
    void breakerStopsHammeringADeadService() {
        status = 503;
        for (int i = 0; i < 4; i++) {
            assertThrows(RuntimeException.class, () -> client.hold("p", "a", 1));
        }
        assertThrows(CallNotPermittedException.class, () -> client.hold("p", "a", 1));
        assertEquals(4, hits.get());
        status = 200;
        client.mint("p", "w", 1); // the chain has its own breaker, still closed
    }

    @Test
    void aRefusalIsAnAnswerNotAnOutage() {
        status = 409;
        for (int i = 0; i < 10; i++) {
            assertThrows(Rejected.class, () -> client.hold("p", "a", 1));
        }
        assertEquals(10, hits.get());
    }

    @Test
    void bulkheadKeepsOneSlowServiceFromTakingEverything() throws Exception {
        gate = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            executor.submit(() -> client.mint("a", "w", 1));
            executor.submit(() -> client.mint("b", "w", 1));
            while (hits.get() < 2) {
                Thread.sleep(5);
            }
            assertThrows(BulkheadFullException.class, () -> client.mint("c", "w", 1));
            gate.countDown();
        }
    }

    /** The consumer side of the contract that LedgerContractTest checks from the other end. */
    @Test
    void sendsExactlyWhatTheContractSays() throws Exception {
        JsonNode contract = new ObjectMapper().readTree(Path.of("../../api-contracts/payments-to-ledger.json").toFile());
        for (JsonNode call : contract) {
            String ref = call.get("path").asText().split("/")[2];
            String account = call.get("body").get("account").asText();
            long amount = call.get("body").get("amount").asLong();
            switch (call.get("name").asText()) {
                case "settle" -> client.settle(ref, account, amount);
                case "release" -> client.release(ref, account, amount);
                default -> client.hold(ref, account, amount);
            }
            assertEquals(call.get("method").asText(), lastMethod);
            assertEquals(call.get("path").asText(), lastPath);
            assertEquals(call.get("body"), new ObjectMapper().readTree(lastBody));
        }
    }
}
