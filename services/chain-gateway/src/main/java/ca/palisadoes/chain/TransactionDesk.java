// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.chain;

import ca.palisadoes.core.NonceManager;
import ca.palisadoes.starter.ErrorResponses.Refused;
import ca.palisadoes.starter.Outbox;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.web3j.crypto.Hash;
import org.web3j.crypto.RawTransaction;
import org.web3j.crypto.TransactionDecoder;
import org.web3j.protocol.core.methods.response.TransactionReceipt;

/**
 * Sends token transactions so that a crash at any point loses nothing and doubles nothing.
 *
 * <p>The signed transaction is saved before it is sent. After a crash the same bytes are sent again: they carry
 * the same nonce, so the chain can run them only once.
 *
 * <p>One instance may run at a time per signing key, since the nonce counter is in memory.
 */
@Service
public class TransactionDesk {

    static final BigInteger FIRST_TIP = BigInteger.valueOf(1_000_000_000);
    private static final Logger LOG = LoggerFactory.getLogger(TransactionDesk.class);

    public record Tx(String ref, String kind, String paymentRef, String wallet, long amount, long nonce, String raw,
                     String hash, BigDecimal tip, BigDecimal maxFee, String status, String account, OffsetDateTime sentAt) {}

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final ChainClient chain;
    private final TransactionSigner signer;
    private final Outbox outbox;
    private final GatewayApplication.Settings settings;
    private final NonceManager nonces;
    private final ReentrantLock numbering = new ReentrantLock();
    private final ObjectMapper json = new ObjectMapper();

    TransactionDesk(JdbcClient jdbc, TransactionTemplate tx, ChainClient chain, TransactionSigner signer,
                    Outbox outbox, GatewayApplication.Settings settings) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.chain = chain;
        this.signer = signer;
        this.outbox = outbox;
        this.settings = settings;
        this.nonces = new NonceManager(this::firstFreeNonce);
    }

    public Tx mint(String ref, String wallet, long amount) {
        return submit("mint:" + ref, "MINT", ref, wallet, amount, null);
    }

    public Tx burn(String ref, String wallet, long amount, String account) {
        return submit("burn:" + ref, "BURN", ref, wallet, amount, account);
    }

    public Optional<Tx> find(String ref) {
        return jdbc.sql("select * from chain_tx where ref = ?").param(ref).query(Tx.class).optional();
    }

    private Tx submit(String ref, String kind, String paymentRef, String wallet, long amount, String account) {
        var existing = find(ref);
        if (existing.isPresent()) {
            return requireSame(existing.get(), wallet, amount);
        }
        String data = ChainClient.callData(kind.equals("MINT") ? "mint" : "burn", paymentRef, wallet, amount);
        BigInteger gas;
        try {
            gas = chain.estimateGas(signer.address(), data);
        } catch (ChainClient.NodeError e) {
            // The dry run reverted: frozen wallet, paused token, or not enough tokens to burn.
            throw new Refused(HttpStatus.CONFLICT, "The token contract refuses: " + e.getMessage());
        }

        Tx saved;
        // Checking, numbering and saving happen under one lock. Otherwise the loser of a race could hand back a
        // number after higher ones were used, and that gap would block every payment behind it.
        numbering.lock();
        try {
            existing = find(ref);
            if (existing.isPresent()) {
                return requireSame(existing.get(), wallet, amount);
            }
            saved = save(ref, kind, paymentRef, wallet, amount, account, data, gas);
        } finally {
            numbering.unlock();
        }
        send(saved);
        return saved;
    }

    private Tx save(String ref, String kind, String paymentRef, String wallet, long amount, String account,
                    String data, BigInteger gas) {
        long nonce = nonces.take();
        try {
            BigInteger maxFee = currentBaseFee().shiftLeft(1).add(FIRST_TIP);
            String raw = signed(nonce, gas, data, FIRST_TIP, maxFee);
            return tx.execute(status -> {
                jdbc.sql("""
                        insert into chain_tx (ref, kind, payment_ref, wallet, amount, nonce, raw, hash, tip, max_fee, status, account)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?)""")
                        .params(Arrays.asList(ref, kind, paymentRef, wallet, amount, nonce, raw, Hash.sha3(raw),
                                new BigDecimal(FIRST_TIP), new BigDecimal(maxFee), account)).update();
                rememberHash(Hash.sha3(raw), ref);
                return find(ref).orElseThrow();
            });
        } catch (Exception e) {
            nonces.giveBack(nonce); // nothing was saved, so nothing was sent
            throw e instanceof RuntimeException r ? r : new IllegalStateException(e);
        }
    }

    /** Runs all the time, and does the recovery after a restart as well. */
    @Scheduled(fixedDelayString = "${palisadoes.chain.poll-ms:500}")
    void followPending() {
        List<Tx> pending = jdbc.sql("select * from chain_tx where status = 'PENDING' order by nonce limit 200").query(Tx.class).list();
        if (pending.isEmpty()) {
            return;
        }
        long head = chain.head();
        for (Tx t : pending) {
            var receipt = minedReceipt(t.ref());
            if (receipt.isPresent()) {
                if (head - receipt.get().getBlockNumber().longValueExact() + 1 >= settings.confirmations()) {
                    finish(t, receipt.get());
                }
            } else if (t.sentAt().plus(settings.stuckAfter()).isBefore(OffsetDateTime.now())) {
                raiseFee(t);
            } else {
                send(t);
            }
        }
    }

    private void finish(Tx t, TransactionReceipt receipt) {
        boolean worked = receipt.isStatusOK();
        tx.executeWithoutResult(status -> {
            jdbc.sql("update chain_tx set status = ?, hash = ? where ref = ? and status = 'PENDING'")
                    .params(worked ? "FINAL" : "FAILED", receipt.getTransactionHash(), t.ref()).update();
            if (t.kind().equals("BURN")) {
                announce(t.paymentRef(), t.account(), worked ? "redemption.burned" : "redemption.burn-failed");
            }
        });
    }

    void announce(String redemption, String account, String type) {
        try {
            outbox.publish("chain.redemptions", account, type, json.writeValueAsString(Map.of("id", redemption, "account", account)));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Same nonce, higher fee: the new version replaces the stuck one, and only one of them can ever be mined. */
    private void raiseFee(Tx t) {
        try {
            BigInteger tip = bump(t.tip());
            BigInteger maxFee = bump(t.maxFee()).max(currentBaseFee().shiftLeft(1).add(tip));
            String data = ChainClient.callData(t.kind().equals("MINT") ? "mint" : "burn", t.paymentRef(), t.wallet(), t.amount());
            // Reuse the first gas limit. A new estimate may run on top of the waiting transaction itself, and the
            // contract would then refuse the reference as already used.
            BigInteger gas = TransactionDecoder.decode(t.raw()).getGasLimit();
            String raw = signed(t.nonce(), gas, data, tip, maxFee);
            tx.executeWithoutResult(status -> {
                rememberHash(Hash.sha3(raw), t.ref());
                jdbc.sql("update chain_tx set raw = ?, hash = ?, tip = ?, max_fee = ?, sent_at = now() where ref = ?")
                        .params(raw, Hash.sha3(raw), new BigDecimal(tip), new BigDecimal(maxFee), t.ref()).update();
            });
            LOG.info("Raised the fee of {} at nonce {}", t.ref(), t.nonce());
            chain.broadcast(raw);
        } catch (Exception e) {
            LOG.warn("Could not raise the fee of {}: {}", t.ref(), e.getMessage());
        }
    }

    private void send(Tx t) {
        try {
            chain.broadcast(t.raw());
        } catch (RuntimeException e) {
            // Saved already, so the follow-up loop sends it again.
            LOG.warn("Could not send {} yet: {}", t.ref(), e.getMessage());
        }
    }

    private Optional<TransactionReceipt> minedReceipt(String ref) {
        return jdbc.sql("select hash from chain_tx_hash where ref = ?").param(ref).query(String.class).list().stream()
                .map(chain::receipt).flatMap(Optional::stream).findFirst();
    }

    /** The database may know of transactions that the chain has not mined yet. Never reuse their nonces. */
    private long firstFreeNonce() {
        long saved = jdbc.sql("select coalesce(max(nonce), -1) + 1 from chain_tx").query(Long.class).single();
        return Math.max(saved, chain.nonceOf(signer.address()));
    }

    private String signed(long nonce, BigInteger gas, String data, BigInteger tip, BigInteger maxFee) throws Exception {
        return signer.sign(RawTransaction.createTransaction(chain.chainId(), BigInteger.valueOf(nonce), gas,
                chain.token(), BigInteger.ZERO, data, tip, maxFee));
    }

    private BigInteger currentBaseFee() {
        return chain.block(chain.head()).orElseThrow().baseFee();
    }

    /** Nodes ignore a replacement that pays less than 10% more. */
    static BigInteger bump(BigDecimal fee) {
        return fee.toBigInteger().multiply(BigInteger.valueOf(5)).divide(BigInteger.valueOf(4)).add(BigInteger.ONE);
    }

    private void rememberHash(String hash, String ref) {
        jdbc.sql("insert into chain_tx_hash (hash, ref) values (?, ?) on conflict do nothing").params(hash, ref).update();
    }

    private static Tx requireSame(Tx existing, String wallet, long amount) {
        if (!existing.wallet().equalsIgnoreCase(wallet) || existing.amount() != amount) {
            throw new Refused(HttpStatus.UNPROCESSABLE_ENTITY, existing.ref() + " was already used for something else");
        }
        return existing;
    }
}
