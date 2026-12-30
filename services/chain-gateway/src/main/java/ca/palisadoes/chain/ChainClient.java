// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.chain;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.web3j.abi.EventEncoder;
import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.FunctionReturnDecoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Event;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.generated.Bytes32;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.crypto.Hash;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameter;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.Request;
import org.web3j.protocol.core.Response;
import org.web3j.protocol.core.methods.request.EthFilter;
import org.web3j.protocol.core.methods.request.Transaction;
import org.web3j.protocol.core.methods.response.EthBlock;
import org.web3j.protocol.core.methods.response.EthLog;
import org.web3j.protocol.core.methods.response.Log;
import org.web3j.protocol.core.methods.response.TransactionReceipt;

/** All conversation with the blockchain node. An error answer from the node becomes an exception, never a null. */
@Component
class ChainClient {

    static final String MINTED = EventEncoder.encode(new Event("Minted", List.of(
            new TypeReference<Bytes32>(true) {}, new TypeReference<Address>(true) {}, new TypeReference<Uint256>() {})));
    static final String BURNED = EventEncoder.encode(new Event("Burned", List.of(
            new TypeReference<Bytes32>(true) {}, new TypeReference<Address>(true) {}, new TypeReference<Uint256>() {})));

    /** The node answered, and the answer was an error. */
    static class NodeError extends RuntimeException {
        NodeError(String message) {
            super(message);
        }
    }

    record Block(long number, String hash, String parentHash, BigInteger baseFee) {}

    private final Web3j node;
    private final String token;
    private volatile long chainId;

    ChainClient(Web3j node, GatewayApplication.Settings settings) {
        this.node = node;
        this.token = settings.token();
    }

    String token() {
        return token;
    }

    /** Payment references become 32 bytes by hashing, so any length works and nothing private goes on chain. */
    static byte[] ref32(String ref) {
        return Hash.sha3(ref.getBytes(StandardCharsets.UTF_8));
    }

    static String callData(String function, String paymentRef, String wallet, long amount) {
        return FunctionEncoder.encode(new Function(function,
                List.of(new Bytes32(ref32(paymentRef)), new Address(wallet), new Uint256(amount)), List.of()));
    }

    /** Asked once: a chain never changes its id, and this is needed for every signature. */
    long chainId() {
        if (chainId == 0) {
            chainId = ask(node.ethChainId()).getChainId().longValueExact();
        }
        return chainId;
    }

    long nonceOf(String address) {
        return ask(node.ethGetTransactionCount(address, DefaultBlockParameterName.LATEST)).getTransactionCount().longValueExact();
    }

    /** Doubles as a dry run: a mint that would revert fails here, before it uses up a nonce. */
    BigInteger estimateGas(String from, String data) {
        var used = ask(node.ethEstimateGas(Transaction.createEthCallTransaction(from, token, data))).getAmountUsed();
        return used.multiply(BigInteger.valueOf(6)).divide(BigInteger.valueOf(5));
    }

    long totalSupply() {
        var call = new Function("totalSupply", List.of(), List.of(new TypeReference<Uint256>() {}));
        var answer = ask(node.ethCall(Transaction.createEthCallTransaction(null, token, FunctionEncoder.encode(call)),
                DefaultBlockParameterName.LATEST));
        return ((BigInteger) FunctionReturnDecoder.decode(answer.getValue(), call.getOutputParameters())
                .getFirst().getValue()).longValueExact();
    }

    /** Sends, and shrugs if the node already has it: after a crash we cannot know, so we always send again. */
    void broadcast(String raw) {
        try {
            ask(node.ethSendRawTransaction(raw));
        } catch (NodeError e) {
            String text = e.getMessage().toLowerCase(java.util.Locale.ROOT);
            if (!text.contains("known") && !text.contains("already") && !text.contains("nonce too low")) {
                throw e;
            }
        }
    }

    Optional<TransactionReceipt> receipt(String hash) {
        return ask(node.ethGetTransactionReceipt(hash)).getTransactionReceipt();
    }

    long head() {
        return ask(node.ethBlockNumber()).getBlockNumber().longValueExact();
    }

    Optional<Block> block(long number) {
        EthBlock.Block b = ask(node.ethGetBlockByNumber(DefaultBlockParameter.valueOf(BigInteger.valueOf(number)), false)).getBlock();
        return b == null ? Optional.empty() : Optional.of(new Block(number, b.getHash(), b.getParentHash(),
                b.getBaseFeePerGas() == null ? BigInteger.ZERO : b.getBaseFeePerGas()));
    }

    /** Asks by block hash, so the logs cannot come from a different block that took its place meanwhile. */
    List<Log> tokenLogs(String blockHash) {
        var filter = new EthFilter(blockHash, token);
        filter.addOptionalTopics(MINTED, BURNED);
        return ask(node.ethGetLogs(filter)).getLogs().stream().map(l -> ((EthLog.LogObject) l.get()).get()).toList();
    }

    private static <T extends Response<?>> T ask(Request<?, T> request) {
        try {
            T response = request.send();
            if (response.hasError()) {
                throw new NodeError(response.getError().getMessage());
            }
            return response;
        } catch (IOException e) {
            throw new java.io.UncheckedIOException("Blockchain node unreachable", e);
        }
    }
}
