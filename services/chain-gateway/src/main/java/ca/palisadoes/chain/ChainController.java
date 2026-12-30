// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.chain;

import ca.palisadoes.starter.ErrorResponses.Refused;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ChainController {

    record NewMint(@NotNull @Pattern(regexp = "0x[0-9a-fA-F]{40}") String wallet, @Positive long amount) {}

    record MintStatus(String status, String txHash) {}

    private final TransactionDesk desk;
    private final EventIndexer indexer;
    private final ChainClient chain;
    private final TransactionSigner signer;

    ChainController(TransactionDesk desk, EventIndexer indexer, ChainClient chain, TransactionSigner signer) {
        this.desk = desk;
        this.indexer = indexer;
        this.chain = chain;
        this.signer = signer;
    }

    @PutMapping("/mints/{ref}")
    MintStatus mint(@PathVariable String ref, @Valid @RequestBody NewMint body) {
        return show(desk.mint(ref, body.wallet(), body.amount()));
    }

    @GetMapping("/mints/{ref}")
    MintStatus mint(@PathVariable String ref) {
        return show(desk.find("mint:" + ref).orElseThrow(() -> new Refused(HttpStatus.NOT_FOUND, "No mint " + ref)));
    }

    @GetMapping("/mints")
    Map<String, Long> mints() {
        return indexer.minted();
    }

    @GetMapping("/supply")
    Map<String, Long> supply() {
        return Map.of("contract", chain.totalSupply(), "events", indexer.supplyFromEvents());
    }

    @GetMapping("/signer")
    Map<String, String> signer() {
        return Map.of("address", signer.address());
    }

    private static MintStatus show(TransactionDesk.Tx t) {
        return new MintStatus(t.status(), t.hash());
    }
}
