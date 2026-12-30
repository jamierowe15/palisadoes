// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.core;

import ca.palisadoes.core.Secp256k1.Point;
import ca.palisadoes.core.Secp256k1.Signature;
import java.math.BigInteger;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.Security;
import java.security.interfaces.ECPublicKey;
import java.util.Arrays;

/** A signing key that lives inside a PKCS#11 device. The program can ask it to sign, but can never read it. */
public final class HsmKey {

    private final Provider provider;
    private final PrivateKey handle;
    private final Point publicKey;

    private HsmKey(Provider provider, PrivateKey handle, Point publicKey) {
        this.provider = provider;
        this.handle = handle;
        this.publicKey = publicKey;
    }

    public static HsmKey open(Path pkcs11Config, char[] pin, String alias) throws Exception {
        Provider provider = Security.getProvider("SunPKCS11").configure(pkcs11Config.toString());
        KeyStore store = KeyStore.getInstance("PKCS11", provider);
        store.load(null, pin);
        var key = (PrivateKey) store.getKey(alias, null);
        if (key == null) {
            throw new IllegalArgumentException("No key named " + alias);
        }
        var point = ((ECPublicKey) store.getCertificate(alias).getPublicKey()).getW();
        return new HsmKey(provider, key, new Point(point.getAffineX(), point.getAffineY()));
    }

    public Point publicKey() {
        return publicKey;
    }

    public boolean isExtractable() {
        return handle.getEncoded() != null;
    }

    public Signature sign(byte[] hash32) throws Exception {
        var signer = java.security.Signature.getInstance("NONEwithECDSAinP1363Format", provider);
        signer.initSign(handle);
        signer.update(hash32);
        byte[] raw = signer.sign();
        return new Signature(new BigInteger(1, Arrays.copyOf(raw, 32)),
                new BigInteger(1, Arrays.copyOfRange(raw, 32, 64))).lowS();
    }
}
