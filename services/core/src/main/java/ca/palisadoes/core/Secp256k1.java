// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.core;

import java.math.BigInteger;

/** Just enough curve arithmetic to verify signatures and show threshold signing. Not constant-time: study use only. */
public final class Secp256k1 {

    public static final BigInteger P = new BigInteger("fffffffffffffffffffffffffffffffffffffffffffffffffffffffefffffc2f", 16);
    public static final BigInteger N = new BigInteger("fffffffffffffffffffffffffffffffebaaedce6af48a03bbfd25e8cd0364141", 16);
    public static final Point G = new Point(
            new BigInteger("79be667ef9dcbbac55a06295ce870b07029bfcdb2dce28d959f2815b16f81798", 16),
            new BigInteger("483ada7726a3c4655da4fbfc0e1108a8fd17b448a68554199c47d08ffb10d4b8", 16));

    public record Point(BigInteger x, BigInteger y) {
        public static final Point INFINITY = new Point(null, null);

        public Point plus(Point o) {
            if (this == INFINITY) {
                return o;
            }
            if (o == INFINITY) {
                return this;
            }
            BigInteger slope;
            if (x.equals(o.x)) {
                if (!y.equals(o.y) || y.signum() == 0) {
                    return INFINITY;
                }
                slope = x.pow(2).multiply(BigInteger.valueOf(3)).multiply(y.shiftLeft(1).modInverse(P)).mod(P);
            } else {
                slope = o.y.subtract(y).multiply(o.x.subtract(x).modInverse(P)).mod(P);
            }
            BigInteger rx = slope.pow(2).subtract(x).subtract(o.x).mod(P);
            return new Point(rx, slope.multiply(x.subtract(rx)).subtract(y).mod(P));
        }

        public Point times(BigInteger k) {
            Point sum = INFINITY;
            Point step = this;
            for (int i = 0; i < k.bitLength(); i++) {
                if (k.testBit(i)) {
                    sum = sum.plus(step);
                }
                step = step.plus(step);
            }
            return sum;
        }

        public boolean onCurve() {
            return y.pow(2).mod(P).equals(x.pow(3).add(BigInteger.valueOf(7)).mod(P));
        }
    }

    public record Signature(BigInteger r, BigInteger s) {
        /** Ethereum rejects the higher of the two valid s values, because it allows a signature to be altered. */
        public Signature lowS() {
            return s.compareTo(N.shiftRight(1)) > 0 ? new Signature(r, N.subtract(s)) : this;
        }
    }

    private Secp256k1() {}

    public static boolean verify(Point publicKey, BigInteger hash, Signature signature) {
        BigInteger w = signature.s().modInverse(N);
        Point point = G.times(hash.multiply(w).mod(N)).plus(publicKey.times(signature.r().multiply(w).mod(N)));
        return point != Point.INFINITY && point.x().mod(N).equals(signature.r());
    }
}
