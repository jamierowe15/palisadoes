// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.chain;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;

import ca.palisadoes.starter.ErrorResponses.Refused;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigInteger;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.DynamicBytes;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.generated.Bytes32;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.Hash;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.Request;
import org.web3j.protocol.core.Response;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.RawTransactionManager;
import org.web3j.tx.response.PollingTransactionReceiptProcessor;
import org.web3j.utils.Numeric;

/** Runs against Anvil, a local Ethereum chain that can be told to misbehave. Needs "forge build" first. */
@SpringBootTest(properties = {"JWT_PUBLIC_KEY=classpath:/test.pub.pem", "palisadoes.chain.stuck-after=3s",
        "palisadoes.chain.poll-ms=200"})
@Testcontainers
class ChainGatewayIT {

    /** Anvil's published test key. It is in every Ethereum tutorial and must never hold anything. */
    static final String KEY = "0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80";
    static final String WALLET = "0x70997970C51812dc3A010C7d01b50e0d17dc79C8";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @Container
    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.9.1");

    @Container
    static final GenericContainer<?> ANVIL = new GenericContainer<>("ghcr.io/foundry-rs/foundry:v1.7.1")
            .withCreateContainerCmdModifier(c -> c.withEntrypoint("anvil"))
            .withCommand("--host", "0.0.0.0", "--hardfork", "prague").withExposedPorts(8545)
            .waitingFor(Wait.forLogMessage(".*Listening on.*", 1));

    static HttpService rpc;

    @DynamicPropertySource
    static void chain(DynamicPropertyRegistry registry) {
        registry.add("palisadoes.chain.rpc-url", ChainGatewayIT::rpcUrl);
        registry.add("palisadoes.chain.local-key", () -> KEY);
        // The build machine also has an HSM set up, for SigningTest. Its key has no permission on this chain.
        registry.add("palisadoes.chain.pkcs11-config", () -> "");
        registry.add("palisadoes.chain.token", ChainGatewayIT::deployToken);
    }

    static String rpcUrl() {
        return "http://" + ANVIL.getHost() + ":" + ANVIL.getMappedPort(8545);
    }

    static String token;

    static synchronized String deployToken() {
        if (token != null) {
            return token;
        }
        try {
            rpc = new HttpService(rpcUrl());
            var web3 = Web3j.build(rpc);
            var me = Credentials.create(KEY);
            var manager = new RawTransactionManager(web3, me, 31337);
            String implementation = deploy(web3, manager, "DepositToken.sol/DepositToken.json", "");
            String init = FunctionEncoder.encode(new Function("initialize", List.of(new Address(me.getAddress())), List.of()));
            token = deploy(web3, manager, "ERC1967Proxy.sol/ERC1967Proxy.json", FunctionEncoder.encodeConstructor(
                    List.of(new Address(implementation), new DynamicBytes(Numeric.hexStringToByteArray(init)))));
            for (String role : List.of("MINTER_ROLE", "BURNER_ROLE")) {
                String grant = FunctionEncoder.encode(new Function("grantRole",
                        List.of(new Bytes32(Hash.sha3(role.getBytes())), new Address(me.getAddress())), List.of()));
                wait(web3, manager.sendTransaction(BigInteger.valueOf(3_000_000_000L), BigInteger.valueOf(200_000), token, grant,
                        BigInteger.ZERO).getTransactionHash());
            }
            return token;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String deploy(Web3j web3, RawTransactionManager manager, String artifact, String arguments) throws Exception {
        String code = new ObjectMapper().readTree(Path.of("../../contracts/out", artifact).toFile())
                .get("bytecode").get("object").asText();
        return wait(web3, manager.sendTransaction(BigInteger.valueOf(3_000_000_000L), BigInteger.valueOf(6_000_000), null,
                code + arguments, BigInteger.ZERO).getTransactionHash()).getContractAddress();
    }

    private static org.web3j.protocol.core.methods.response.TransactionReceipt wait(Web3j web3, String hash) throws Exception {
        return new PollingTransactionReceiptProcessor(web3, 100, 100).waitForTransactionReceipt(hash);
    }

    public static class Answer extends Response<Object> {}

    /** Test controls that only Anvil has. */
    private static Object anvil(String method, Object... params) {
        try {
            var answer = new Request<>(method, List.of(params), rpc, Answer.class).send();
            assertFalse(answer.hasError(), () -> method + ": " + answer.getError().getMessage());
            return answer.getResult();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Autowired TransactionDesk desk;
    @Autowired EventIndexer indexer;
    @Autowired ChainClient chain;
    @Autowired JdbcClient jdbc;

    /** 400 callers share 16 database connections. One that times out waiting tries again, as a real caller would. */
    private void mintUntilAccepted(String ref) {
        while (true) {
            try {
                desk.mint(ref, WALLET, 10);
                return;
            } catch (org.springframework.dao.DataAccessException | org.springframework.transaction.TransactionException busy) {
                Thread.yield();
            }
        }
    }

    private void untilFinal(String ref) {
        await().atMost(Duration.ofSeconds(60)).until(() -> desk.find(ref).orElseThrow().status().equals("FINAL"));
    }

    @Test
    void twoHundredParallelMintsAllLandOnce() {
        String run = UUID.randomUUID().toString();
        long before = chain.totalSupply();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 200; i++) {
                String ref = run + "-" + i;
                executor.submit(() -> mintUntilAccepted(ref));
                executor.submit(() -> mintUntilAccepted(ref)); // every request is sent twice
            }
        }
        await().atMost(Duration.ofSeconds(90)).until(() -> jdbc.sql(
                "select count(*) from chain_tx where status = 'FINAL' and payment_ref like ?").param(run + "%").query(Long.class).single() == 200);
        assertEquals(before + 2_000, chain.totalSupply());
        await().atMost(Duration.ofSeconds(30)).until(() -> indexer.supplyFromEvents() == chain.totalSupply());
    }

    @Test
    void stuckTransactionIsReplacedAndMintsOnce() {
        String ref = UUID.randomUUID().toString();
        long before = chain.totalSupply();
        anvil("evm_setAutomine", false);
        String firstHash = desk.mint(ref, WALLET, 50).hash();
        await().atMost(Duration.ofSeconds(30)).until(() -> !desk.find("mint:" + ref).orElseThrow().hash().equals(firstHash));
        anvil("evm_setAutomine", true);
        anvil("evm_mine");
        untilFinal("mint:" + ref);
        assertEquals(before + 50, chain.totalSupply());
    }

    @Test
    void crashBetweenSavingAndSendingLosesNothing() {
        String ref = UUID.randomUUID().toString();
        long before = chain.totalSupply();
        anvil("evm_setAutomine", false);
        var saved = desk.mint(ref, WALLET, 70);
        anvil("anvil_dropTransaction", saved.hash()); // as if we died before sending
        anvil("evm_setAutomine", true);
        untilFinal("mint:" + ref);
        assertEquals(before + 70, chain.totalSupply());
    }

    @Test
    void indexerUnwindsAReorganization() {
        await().atMost(Duration.ofSeconds(30)).until(() -> indexer.supplyFromEvents() == chain.totalSupply());
        long before = indexer.supplyFromEvents();
        Object snapshot = anvil("evm_snapshot");
        String ref = UUID.randomUUID().toString();
        desk.mint(ref, WALLET, 90);
        untilFinal("mint:" + ref);
        await().atMost(Duration.ofSeconds(30)).until(() -> indexer.supplyFromEvents() == before + 90);

        anvil("evm_revert", snapshot);
        anvil("evm_mine"); // a different block at the same height
        await().atMost(Duration.ofSeconds(30)).until(() -> indexer.supplyFromEvents() == before);

        // The transaction comes back in the new history, as it does after a real reorganization.
        chain.broadcast(desk.find("mint:" + ref).orElseThrow().raw());
        await().atMost(Duration.ofSeconds(30)).until(() -> indexer.supplyFromEvents() == before + 90);
    }

    @Test
    void impossibleBurnIsRefusedBeforeItCostsANonce() {
        assertThrows(Refused.class, () -> desk.burn(UUID.randomUUID().toString(), "0x" + "9".repeat(40), 1, "ACC"));
    }

    @Test
    void referenceCannotBeReusedForAnotherAmount() {
        String ref = UUID.randomUUID().toString();
        desk.mint(ref, WALLET, 5);
        assertThrows(Refused.class, () -> desk.mint(ref, WALLET, 6));
        untilFinal("mint:" + ref); // so that it cannot disturb the next test's totals
    }
}
