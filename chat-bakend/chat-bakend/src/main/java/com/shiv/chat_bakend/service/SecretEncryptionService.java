package com.shiv.chat_bakend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Provides authenticated encryption at rest (AES-256-GCM) for TOTP secrets
 * and domain-separated HMAC-SHA256 hashing for single-use recovery codes.
 *
 * <p>Uses standard JCA primitives only; fails closed if {@code totp.encryption-key}
 * is missing or not a valid Base64-encoded 32-byte (256-bit) key.</p>
 */
@Service
public class SecretEncryptionService {

    private static final String AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String VERSION_PREFIX = "v1";
    private static final int REQUIRED_KEY_BYTES = 32;
    private static final int GCM_IV_LENGTH_BYTES = 12;
    private static final int GCM_TAG_LENGTH_BITS = 128;
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final byte[] RECOVERY_DOMAIN_CONTEXT = "nexuschat-recovery-code-v1".getBytes(StandardCharsets.UTF_8);

    private final SecretKey encryptionKey;
    private final SecretKey recoveryHmacKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public SecretEncryptionService(@Value("${totp.encryption-key}") String base64Key) {
        if (base64Key == null || base64Key.isBlank()) {
            throw new IllegalStateException("TOTP encryption key (TOTP_ENCRYPTION_KEY) must be configured.");
        }
        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(base64Key.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("TOTP encryption key (TOTP_ENCRYPTION_KEY) must be valid Base64.", ex);
        }
        if (keyBytes.length != REQUIRED_KEY_BYTES) {
            throw new IllegalStateException("TOTP encryption key (TOTP_ENCRYPTION_KEY) must decode to exactly 32 bytes (256 bits).");
        }
        this.encryptionKey = new SecretKeySpec(keyBytes, "AES");
        this.recoveryHmacKey = new SecretKeySpec(deriveRecoveryKey(keyBytes), HMAC_ALGORITHM);
    }

    public String encrypt(String plaintext) {
        if (plaintext == null || plaintext.isEmpty()) {
            throw new IllegalArgumentException("Secret value to encrypt must not be empty.");
        }
        try {
            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            return VERSION_PREFIX
                    + ":" + Base64.getEncoder().encodeToString(iv)
                    + ":" + Base64.getEncoder().encodeToString(ciphertext);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to encrypt secret value.", ex);
        }
    }

    public String decrypt(String encryptedPayload) {
        if (encryptedPayload == null || encryptedPayload.isBlank()) {
            throw new IllegalArgumentException("Encrypted secret payload must not be empty.");
        }
        String[] parts = encryptedPayload.split(":");
        if (parts.length != 3 || !VERSION_PREFIX.equals(parts[0])) {
            throw new IllegalStateException("Unsupported encrypted secret format.");
        }
        try {
            byte[] iv = Base64.getDecoder().decode(parts[1]);
            byte[] ciphertext = Base64.getDecoder().decode(parts[2]);

            Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            byte[] plaintext = cipher.doFinal(ciphertext);
            return new String(plaintext, StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to decrypt secret value.", ex);
        }
    }

    public String hashRecoveryCode(String normalizedCode) {
        if (normalizedCode == null || normalizedCode.isBlank()) {
            throw new IllegalArgumentException("Recovery code must not be empty.");
        }
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(recoveryHmacKey);
            byte[] digest = mac.doFinal(normalizedCode.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to hash recovery code.", ex);
        }
    }

    public boolean constantTimeHashEquals(String expectedHex, String candidateHex) {
        if (expectedHex == null || candidateHex == null) {
            return false;
        }
        return MessageDigest.isEqual(
                expectedHex.getBytes(StandardCharsets.UTF_8),
                candidateHex.getBytes(StandardCharsets.UTF_8)
        );
    }

    private static byte[] deriveRecoveryKey(byte[] masterKey) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(masterKey, HMAC_ALGORITHM));
            return mac.doFinal(RECOVERY_DOMAIN_CONTEXT);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to derive recovery code hashing key.", ex);
        }
    }
}
