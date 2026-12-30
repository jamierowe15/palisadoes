// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.core;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigInteger;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

class SigningTest {

    private static byte[] hash(String text) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(text.getBytes());
    }

    @Test
    void curveMatchesPublishedValue() {
        assertTrue(Secp256k1.G.onCurve());
        assertEquals("c6047f9441ed7d6d3045406e95c07cd85c778e4b8cef3ca7abac09b95c709ee5",
                Secp256k1.G.times(BigInteger.TWO).x().toString(16));
        assertSame(Secp256k1.Point.INFINITY, Secp256k1.G.times(Secp256k1.N));
    }

    @Test
    void twoPartiesSignWithoutEverJoiningTheKey() throws Exception {
        var bank = new TwoPartySigner.Bank();
        var custodian = new TwoPartySigner.Custodian(bank.paillierPublicKey(), bank.encryptedShare());
        var jointKey = custodian.jointKey(bank.publicShare());
        for (String text : List.of("mint 100", "mint 200", "mint 300")) {
            var message = new BigInteger(1, hash(text));
            var bankNonce = bank.startSigning();
            var reply = custodian.sign(message, bankNonce);
            var signature = bank.finish(message, reply.nonce(), reply.partial(), jointKey);
            assertTrue(Secp256k1.verify(jointKey, message, signature));
            assertFalse(Secp256k1.verify(jointKey, message.add(BigInteger.ONE), signature));
            // Neither party's own share is the signing key.
            assertFalse(Secp256k1.verify(bank.publicShare(), message, signature));
        }
    }

    @Test
    void tamperedPartialSignatureIsNeverReleased() throws Exception {
        var bank = new TwoPartySigner.Bank();
        var custodian = new TwoPartySigner.Custodian(bank.paillierPublicKey(), bank.encryptedShare());
        var jointKey = custodian.jointKey(bank.publicShare());
        var message = new BigInteger(1, hash("mint 100"));
        var reply = custodian.sign(message, bank.startSigning());
        assertThrows(IllegalStateException.class,
                () -> bank.finish(message, reply.nonce(), reply.partial().add(BigInteger.ONE), jointKey));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "PKCS11_CONFIG", matches = ".+")
    void hsmSignsAndKeepsItsKey() throws Exception {
        var key = HsmKey.open(Path.of(System.getenv("PKCS11_CONFIG")),
                System.getenv("PKCS11_PIN").toCharArray(), "treasury");
        assertFalse(key.isExtractable());
        byte[] message = hash("mint 100");
        assertTrue(Secp256k1.verify(key.publicKey(), new BigInteger(1, message), key.sign(message)));
    }
}
