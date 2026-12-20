package com.shiv.chat_bakend.service;

import com.shiv.chat_bakend.model.RecoveryCodeEn;
import com.shiv.chat_bakend.model.UserEn;
import com.shiv.chat_bakend.repository.RecoveryCodeRepo;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Generates, hashes, verifies, consumes, and regenerates single-use recovery codes.
 * Plaintext codes are returned ONCE at generation time and NEVER persisted or logged.
 */
@Service
public class RecoveryCodeService {

    public static final int RECOVERY_CODE_COUNT = 10;
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // Excludes ambiguous 0/O/1/I
    private static final int RAW_CODE_LENGTH = 12; // ~60 bits per code (32^12), formatted XXXX-XXXX-XXXX

    private final RecoveryCodeRepo recoveryCodeRepo;
    private final SecretEncryptionService secretEncryptionService;
    private final SecureRandom secureRandom = new SecureRandom();

    public RecoveryCodeService(
            RecoveryCodeRepo recoveryCodeRepo,
            SecretEncryptionService secretEncryptionService
    ) {
        this.recoveryCodeRepo = recoveryCodeRepo;
        this.secretEncryptionService = secretEncryptionService;
    }

    @Transactional
    public List<String> generateAndReplaceCodes(UserEn user) {
        recoveryCodeRepo.deleteAllByUserId(user.getId());

        List<String> plaintextCodes = new ArrayList<>(RECOVERY_CODE_COUNT);
        List<RecoveryCodeEn> entities = new ArrayList<>(RECOVERY_CODE_COUNT);

        for (int i = 0; i < RECOVERY_CODE_COUNT; i++) {
            String formatted = generateFormattedCode();
            String normalized = normalizeCode(formatted);
            String hash = secretEncryptionService.hashRecoveryCode(normalized);

            plaintextCodes.add(formatted);
            entities.add(RecoveryCodeEn.builder()
                    .user(user)
                    .codeHash(hash)
                    .used(false)
                    .build());
        }

        recoveryCodeRepo.saveAll(entities);
        return plaintextCodes;
    }

    /**
     * Verifies and atomically marks a single-use recovery code as consumed.
     *
     * @return {@code true} only if a matching unused recovery code was atomically consumed
     */
    @Transactional
    public boolean consumeRecoveryCode(Long userId, String rawCode) {
        String normalized = normalizeCode(rawCode);
        if (normalized.length() != RAW_CODE_LENGTH) {
            return false;
        }
        String candidateHash = secretEncryptionService.hashRecoveryCode(normalized);
        Optional<RecoveryCodeEn> matchOpt = recoveryCodeRepo.findByUser_IdAndCodeHash(userId, candidateHash);
        if (matchOpt.isEmpty()) {
            return false;
        }
        RecoveryCodeEn match = matchOpt.get();
        if (!secretEncryptionService.constantTimeHashEquals(match.getCodeHash(), candidateHash)) {
            return false;
        }
        int updated = recoveryCodeRepo.markUsedAtomically(match.getId(), LocalDateTime.now());
        return updated == 1;
    }

    public long countRemainingUnused(Long userId) {
        return recoveryCodeRepo.countByUser_IdAndUsedFalse(userId);
    }

    public static String normalizeCode(String rawCode) {
        if (rawCode == null) {
            return "";
        }
        return rawCode.replaceAll("[\\s-]+", "").toUpperCase(Locale.ROOT);
    }

    private String generateFormattedCode() {
        StringBuilder sb = new StringBuilder(RAW_CODE_LENGTH + 2);
        for (int i = 0; i < RAW_CODE_LENGTH; i++) {
            if (i > 0 && i % 4 == 0) {
                sb.append('-');
            }
            sb.append(ALPHABET.charAt(secureRandom.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
