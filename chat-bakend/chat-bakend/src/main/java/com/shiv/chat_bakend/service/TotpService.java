package com.shiv.chat_bakend.service;

import dev.samstevens.totp.code.CodeGenerator;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.HashingAlgorithm;
import dev.samstevens.totp.exceptions.CodeGenerationException;
import dev.samstevens.totp.exceptions.QrGenerationException;
import dev.samstevens.totp.qr.QrData;
import dev.samstevens.totp.qr.QrGenerator;
import dev.samstevens.totp.qr.ZxingPngQrGenerator;
import dev.samstevens.totp.secret.DefaultSecretGenerator;
import dev.samstevens.totp.secret.SecretGenerator;
import dev.samstevens.totp.time.SystemTimeProvider;
import dev.samstevens.totp.time.TimeProvider;
import dev.samstevens.totp.util.Utils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.OptionalLong;

/**
 * Standard Google Authenticator-compatible TOTP service (RFC 6238):
 * 6-digit codes, 30-second time step, HMAC-SHA1, configurable drift tolerance.
 *
 * <p>NEVER logs secrets, provisioning URIs, QR data URIs, or submitted OTP codes.</p>
 */
@Service
public class TotpService {

    public static final int DIGITS = 6;
    public static final int PERIOD_SECONDS = 30;
    public static final HashingAlgorithm ALGORITHM = HashingAlgorithm.SHA1;

    private final SecretGenerator secretGenerator;
    private final CodeGenerator codeGenerator;
    private final TimeProvider timeProvider;
    private final QrGenerator qrGenerator;
    private final String issuer;
    private final int allowedDriftSteps;

    @Autowired
    public TotpService(
            @Value("${totp.issuer:NexusChat}") String issuer,
            @Value("${totp.allowed-drift-steps:1}") int allowedDriftSteps
    ) {
        this(
                new DefaultSecretGenerator(32),
                new DefaultCodeGenerator(ALGORITHM, DIGITS),
                new SystemTimeProvider(),
                new ZxingPngQrGenerator(),
                issuer,
                allowedDriftSteps
        );
    }

    public TotpService(
            SecretGenerator secretGenerator,
            CodeGenerator codeGenerator,
            TimeProvider timeProvider,
            QrGenerator qrGenerator,
            String issuer,
            int allowedDriftSteps
    ) {
        this.secretGenerator = secretGenerator;
        this.codeGenerator = codeGenerator;
        this.timeProvider = timeProvider;
        this.qrGenerator = qrGenerator;
        this.issuer = (issuer == null || issuer.isBlank()) ? "NexusChat" : issuer.trim();
        this.allowedDriftSteps = Math.max(0, Math.min(allowedDriftSteps, 3));
    }

    public String getIssuer() {
        return issuer;
    }

    public String generateSecret() {
        return secretGenerator.generate();
    }

    public QrData buildQrData(String accountLabel, String secret) {
        return new QrData.Builder()
                .label(accountLabel)
                .secret(secret)
                .issuer(issuer)
                .algorithm(ALGORITHM)
                .digits(DIGITS)
                .period(PERIOD_SECONDS)
                .build();
    }

    public String generateQrCodeDataUri(String accountLabel, String secret) {
        QrData data = buildQrData(accountLabel, secret);
        try {
            byte[] imageBytes = qrGenerator.generate(data);
            return Utils.getDataUriForImage(imageBytes, qrGenerator.getImageMimeType());
        } catch (QrGenerationException ex) {
            throw new IllegalStateException("Failed to generate QR code for authenticator setup.", ex);
        }
    }

    /**
     * Verifies a 6-digit TOTP code against the given secret and returns the matching
     * 30-second time-step bucket for atomic replay protection.
     *
     * @return matching time-step if valid and strictly greater than {@code lastUsedStep}, otherwise empty
     */
    public OptionalLong verifyAndGetStep(String secret, String submittedCode, Long lastUsedStep) {
        if (secret == null || secret.isBlank() || submittedCode == null) {
            return OptionalLong.empty();
        }
        String normalizedCode = submittedCode.trim();
        if (normalizedCode.length() != DIGITS || !normalizedCode.chars().allMatch(Character::isDigit)) {
            return OptionalLong.empty();
        }

        long currentStep = Math.floorDiv(timeProvider.getTime(), PERIOD_SECONDS);
        byte[] submittedBytes = normalizedCode.getBytes(StandardCharsets.UTF_8);

        for (int offset = -allowedDriftSteps; offset <= allowedDriftSteps; offset++) {
            long candidateStep = currentStep + offset;
            if (candidateStep < 0) {
                continue;
            }
            if (lastUsedStep != null && candidateStep <= lastUsedStep) {
                continue;
            }
            try {
                String expected = codeGenerator.generate(secret, candidateStep);
                if (MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), submittedBytes)) {
                    return OptionalLong.of(candidateStep);
                }
            } catch (CodeGenerationException ex) {
                throw new IllegalStateException("Failed to evaluate TOTP code.", ex);
            }
        }
        return OptionalLong.empty();
    }

    public long currentTimeStep() {
        return Math.floorDiv(timeProvider.getTime(), PERIOD_SECONDS);
    }
}
