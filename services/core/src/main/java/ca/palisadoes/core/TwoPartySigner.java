// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.core;

import static ca.palisadoes.core.Secp256k1.G;
import static ca.palisadoes.core.Secp256k1.N;

import ca.palisadoes.core.Secp256k1.Point;
import ca.palisadoes.core.Secp256k1.Signature;
import java.math.BigInteger;
import java.security.SecureRandom;

/**
 * Two-party signing, the idea behind MPC wallets, after Lindell (2017). The private key is never assembled:
 * the bank and the custodian each hold one share, and both must take part in every signature.
 *
 * <p>Study version. It leaves out the zero-knowledge proofs that protect against a cheating partner, so it must
 * not guard real funds.
 */
public final class TwoPartySigner {

    private static final SecureRandom RANDOM = new SecureRandom();

    /** Paillier encryption: numbers can be added, and multiplied by a constant, while still encrypted. */
    record Paillier(BigInteger n, BigInteger lambda, BigInteger mu) {
        static Paillier create(int bits) {
            BigInteger p = BigInteger.probablePrime(bits / 2, RANDOM);
            BigInteger q = BigInteger.probablePrime(bits / 2, RANDOM);
            BigInteger lambda = p.subtract(BigInteger.ONE).multiply(q.subtract(BigInteger.ONE));
            return new Paillier(p.multiply(q), lambda, lambda.modInverse(p.multiply(q)));
        }

        static BigInteger encrypt(BigInteger n, BigInteger message) {
            BigInteger square = n.pow(2);
            BigInteger blind = new BigInteger(n.bitLength() - 1, RANDOM).setBit(0);
            return BigInteger.ONE.add(message.multiply(n)).multiply(blind.modPow(n, square)).mod(square);
        }

        BigInteger decrypt(BigInteger cipher) {
            return cipher.modPow(lambda, n.pow(2)).subtract(BigInteger.ONE).divide(n).multiply(mu).mod(n);
        }
    }

    /** Holds share one and the Paillier key. */
    public static final class Bank {
        private final BigInteger share = randomScalar();
        private final Paillier paillier = Paillier.create(2048);
        private BigInteger nonce;

        public Point publicShare() {
            return G.times(share);
        }

        public BigInteger paillierPublicKey() {
            return paillier.n();
        }

        public BigInteger encryptedShare() {
            return Paillier.encrypt(paillier.n(), share);
        }

        public Point startSigning() {
            nonce = randomScalar();
            return G.times(nonce);
        }

        /** Finishes the signature, checks it, and never releases one that is wrong. */
        public Signature finish(BigInteger hash, Point custodianNonce, BigInteger partial, Point jointKey) {
            BigInteger r = custodianNonce.times(nonce).x().mod(N);
            BigInteger s = nonce.modInverse(N).multiply(paillier.decrypt(partial)).mod(N);
            nonce = null;
            Signature signature = new Signature(r, s).lowS();
            if (!Secp256k1.verify(jointKey, hash, signature)) {
                throw new IllegalStateException("Partner sent a bad partial signature");
            }
            return signature;
        }
    }

    /** Holds share two, and only ever sees share one in encrypted form. */
    public static final class Custodian {
        private final BigInteger share = randomScalar();
        private final BigInteger bankPaillierKey;
        private final BigInteger encryptedBankShare;

        public record Reply(Point nonce, BigInteger partial) {}

        public Custodian(BigInteger bankPaillierKey, BigInteger encryptedBankShare) {
            this.bankPaillierKey = bankPaillierKey;
            this.encryptedBankShare = encryptedBankShare;
        }

        public Point jointKey(Point bankPublicShare) {
            return bankPublicShare.times(share);
        }

        public Reply sign(BigInteger hash, Point bankNonce) {
            BigInteger nonce = randomScalar();
            BigInteger r = bankNonce.times(nonce).x().mod(N);
            BigInteger inverse = nonce.modInverse(N);
            BigInteger square = bankPaillierKey.pow(2);
            // Adding a random multiple of N hides our share from the bank and vanishes in the final result.
            BigInteger mask = new BigInteger(512, RANDOM).multiply(N);
            BigInteger plain = inverse.multiply(hash).mod(N).add(mask);
            BigInteger scaled = encryptedBankShare.modPow(inverse.multiply(r).mod(N).multiply(share).mod(N), square);
            return new Reply(G.times(nonce), Paillier.encrypt(bankPaillierKey, plain).multiply(scaled).mod(square));
        }
    }

    private TwoPartySigner() {}

    private static BigInteger randomScalar() {
        BigInteger k;
        do {
            k = new BigInteger(256, RANDOM);
        } while (k.signum() == 0 || k.compareTo(N) >= 0);
        return k;
    }
}
