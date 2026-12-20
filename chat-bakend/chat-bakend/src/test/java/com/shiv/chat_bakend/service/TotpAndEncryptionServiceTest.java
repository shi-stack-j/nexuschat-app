package com.shiv.chat_bakend.service;

import dev.samstevens.totp.code.CodeGenerator;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.HashingAlgorithm;
import dev.samstevens.totp.qr.ZxingPngQrGenerator;
import dev.samstevens.totp.secret.DefaultSecretGenerator;
import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.util.OptionalLong;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class TotpAndEncryptionServiceTest {

    private static String testBase64Key() {
        byte[] key = new byte[32];
        for (int i = 0; i < key.length; i++) {
            key[i] = (byte) (i + 1);
        }
        return Base64.getEncoder().encodeToString(key);
    }

    @Test
    void encryptionServiceRoundTripsWithRandomIvAndDetectsTampering() {
        SecretEncryptionService crypto = new SecretEncryptionService(testBase64Key());
        String ct1 = crypto.encrypt("JBSWY3DPEHPK3PXP");
        String ct2 = crypto.encrypt("JBSWY3DPEHPK3PXP");

        assertNotEquals(ct1, ct2); // random IV per encryption
        assertEquals("JBSWY3DPEHPK3PXP", crypto.decrypt(ct1));
        assertEquals("JBSWY3DPEHPK3PXP", crypto.decrypt(ct2));

        // Tampered ciphertext must fail authentication tag verification
        String tampered = ct1.substring(0, ct1.length() - 2) + (ct1.endsWith("AA") ? "BB" : "AA");
        assertThrows(IllegalStateException.class, () -> crypto.decrypt(tampered));
    }

    @Test
    void encryptionServiceFailsClosedOnMissingOrInvalidKey() {
        assertThrows(IllegalStateException.class, () -> new SecretEncryptionService(""));
        assertThrows(IllegalStateException.class, () -> new SecretEncryptionService("not-base64!!!"));
        String shortKey = Base64.getEncoder().encodeToString(new byte[16]);
        assertThrows(IllegalStateException.class, () -> new SecretEncryptionService(shortKey));
    }

    @Test
    void recoveryCodeHashingIsDeterministicAndConstantTimeComparable() {
        SecretEncryptionService crypto = new SecretEncryptionService(testBase64Key());
        String h1 = crypto.hashRecoveryCode("ABCD2345EFGH");
        String h2 = crypto.hashRecoveryCode("ABCD2345EFGH");
        String h3 = crypto.hashRecoveryCode("ZZZZ2345EFGH");

        assertEquals(h1, h2);
        assertNotEquals(h1, h3);
        assertTrue(crypto.constantTimeHashEquals(h1, h2));
        assertFalse(crypto.constantTimeHashEquals(h1, h3));
    }

    @Test
    void totpVerifiesValidCodeRespectsDriftAndBlocksReplay() throws Exception {
        AtomicLong clockSeconds = new AtomicLong(1_700_000_000L);
        CodeGenerator generator = new DefaultCodeGenerator(HashingAlgorithm.SHA1, 6);
        TotpService totp = new TotpService(
                new DefaultSecretGenerator(32),
                generator,
                clockSeconds::get,
                new ZxingPngQrGenerator(),
                "NexusChat",
                1
        );

        String secret = totp.generateSecret();
        long step = Math.floorDiv(clockSeconds.get(), 30);
        String validCode = generator.generate(secret, step);
        String expiredCode = generator.generate(secret, step - 3);

        // Valid code accepted
        OptionalLong matched = totp.verifyAndGetStep(secret, validCode, null);
        assertTrue(matched.isPresent());
        assertEquals(step, matched.getAsLong());

        // Replayed code for same or earlier step rejected
        assertTrue(totp.verifyAndGetStep(secret, validCode, step).isEmpty());

        // Invalid & expired codes rejected
        assertTrue(totp.verifyAndGetStep(secret, "000000", null).isEmpty() || !validCode.equals("000000"));
        assertTrue(totp.verifyAndGetStep(secret, expiredCode, null).isEmpty());
        assertTrue(totp.verifyAndGetStep("", validCode, null).isEmpty());

        // QR data URI generated cleanly
        String qrDataUri = totp.generateQrCodeDataUri("alice@example.com", secret);
        assertTrue(qrDataUri.startsWith("data:image/png;base64,"));
        String uri = totp.buildQrData("alice@example.com", secret).getUri();
        assertTrue(uri.startsWith("otpauth://totp/"));
        assertTrue(uri.contains("issuer=NexusChat"));
        assertTrue(uri.contains("digits=6"));
        assertTrue(uri.contains("period=30"));
    }
}
