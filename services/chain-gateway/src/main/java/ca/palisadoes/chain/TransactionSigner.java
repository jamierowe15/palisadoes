// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.chain;

import ca.palisadoes.core.HsmKey;
import java.math.BigInteger;
import java.nio.file.Path;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.ECDSASignature;
import org.web3j.crypto.Hash;
import org.web3j.crypto.Keys;
import org.web3j.crypto.RawTransaction;
import org.web3j.crypto.Sign;
import org.web3j.crypto.TransactionEncoder;
import org.web3j.utils.Numeric;

/** Signs transactions with a key this program may never see. */
public abstract class TransactionSigner {

    private final BigInteger publicKey;
    private final String address;

    protected TransactionSigner(BigInteger publicKey) {
        this.publicKey = publicKey;
        this.address = Keys.toChecksumAddress(Numeric.prependHexPrefix(Keys.getAddress(publicKey)));
    }

    protected abstract ECDSASignature sign(byte[] hash) throws Exception;

    static TransactionSigner from(GatewayApplication.Settings settings) throws Exception {
        if (settings.pkcs11Config() != null && !settings.pkcs11Config().isBlank()) {
            var key = HsmKey.open(Path.of(settings.pkcs11Config()), settings.pkcs11Pin().toCharArray(), "treasury");
            BigInteger joined = key.publicKey().x().shiftLeft(256).or(key.publicKey().y());
            return new TransactionSigner(joined) {
                @Override
                protected ECDSASignature sign(byte[] hash) throws Exception {
                    var signature = key.sign(hash);
                    return new ECDSASignature(signature.r(), signature.s());
                }
            };
        }
        if (settings.localKey() == null || settings.localKey().isBlank()) {
            throw new IllegalStateException("Set PKCS11_CONFIG, or LOCAL_KEY for local tests");
        }
        var pair = Credentials.create(settings.localKey()).getEcKeyPair();
        return new TransactionSigner(pair.getPublicKey()) {
            @Override
            protected ECDSASignature sign(byte[] hash) {
                return pair.sign(hash);
            }
        };
    }

    public String address() {
        return address;
    }

    /** Returns the signed transaction, ready to send. */
    public String sign(RawTransaction transaction) throws Exception {
        byte[] hash = Hash.sha3(TransactionEncoder.encode(transaction));
        ECDSASignature signature = sign(hash).toCanonicalised();
        // An HSM returns r and s only. Ethereum also needs to know which of the possible keys signed, so try each.
        for (int recovery = 0; recovery < 4; recovery++) {
            if (publicKey.equals(Sign.recoverFromSignature(recovery, signature, hash))) {
                var full = new Sign.SignatureData((byte) (27 + recovery),
                        Numeric.toBytesPadded(signature.r, 32), Numeric.toBytesPadded(signature.s, 32));
                return Numeric.toHexString(TransactionEncoder.encode(transaction, full));
            }
        }
        throw new IllegalStateException("The signature does not match the key");
    }
}
