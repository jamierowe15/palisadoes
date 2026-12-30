// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.chain;

import java.math.BigInteger;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.web3j.protocol.core.methods.response.Log;
import org.web3j.utils.Numeric;

/**
 * Copies token events into the database, one block at a time. Each block and its events are saved together, so
 * after a restart it continues with the next block. If the chain replaces blocks, it unwinds to the point where
 * both histories agree.
 */
@Component
public class EventIndexer {

    private static final Logger LOG = LoggerFactory.getLogger(EventIndexer.class);
    private static final int BLOCKS_PER_RUN = 500;

    private record Saved(long number, String hash) {}

    private final JdbcClient jdbc;
    private final ChainClient chain;

    EventIndexer(JdbcClient jdbc, ChainClient chain) {
        this.jdbc = jdbc;
        this.chain = chain;
    }

    @Scheduled(fixedDelayString = "${palisadoes.chain.poll-ms:500}")
    @Transactional
    public void index() {
        long head = chain.head();
        for (int i = 0; i < BLOCKS_PER_RUN; i++) {
            var last = jdbc.sql("select number, hash from chain_block order by number desc limit 1").query(Saved.class).optional();
            if (last.isPresent() && !chain.block(last.get().number()).map(b -> b.hash().equals(last.get().hash())).orElse(false)) {
                LOG.warn("Chain reorganized: dropping block {}", last.get().number());
                jdbc.sql("delete from chain_block where number = ?").param(last.get().number()).update();
                continue;
            }
            long next = last.map(s -> s.number() + 1).orElse(0L);
            if (next > head) {
                return;
            }
            var block = chain.block(next);
            if (block.isEmpty() || last.isPresent() && !block.get().parentHash().equals(last.get().hash())) {
                return; // it changed while we looked, so start again on the next run
            }
            jdbc.sql("insert into chain_block (number, hash) values (?, ?)").params(next, block.get().hash()).update();
            for (Log log : chain.tokenLogs(block.get().hash())) {
                jdbc.sql("insert into chain_event (block_number, log_index, kind, ref, wallet, amount) values (?, ?, ?, ?, ?, ?)")
                        .params(next, log.getLogIndex().longValueExact(),
                                log.getTopics().get(0).equals(ChainClient.MINTED) ? "MINT" : "BURN", log.getTopics().get(1),
                                "0x" + log.getTopics().get(2).substring(26),
                                new BigInteger(Numeric.cleanHexPrefix(log.getData()), 16).longValueExact()).update();
            }
        }
    }

    /**
     * Mints seen on chain, by payment reference. Read from the chain's own events and not from what we meant to
     * send, or reconciliation would only compare us with ourselves. An event nobody asked for keeps its hash as name.
     */
    @Transactional(readOnly = true)
    public Map<String, Long> minted() {
        Map<String, String> names = jdbc.sql("select payment_ref from chain_tx where kind = 'MINT'").query(String.class).list()
                .stream().collect(Collectors.toMap(ref -> Numeric.toHexString(ChainClient.ref32(ref)), ref -> ref));
        record Row(String ref, long amount) {}
        return jdbc.sql("select ref, amount from chain_event where kind = 'MINT'")
                .query((rs, n) -> new Row(rs.getString(1), rs.getLong(2))).stream()
                .collect(Collectors.toMap(r -> names.getOrDefault(r.ref(), r.ref()), Row::amount));
    }

    @Transactional(readOnly = true)
    public long supplyFromEvents() {
        return jdbc.sql("select coalesce(sum(case kind when 'MINT' then amount else -amount end), 0) from chain_event")
                .query(Long.class).single();
    }
}
