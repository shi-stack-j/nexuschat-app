package com.shiv.chat_bakend.service;

import com.shiv.chat_bakend.dto.auth.*;
import com.shiv.chat_bakend.enums.AccountStatusEnum;
import com.shiv.chat_bakend.exception.DuplicateResourceException;
import com.shiv.chat_bakend.exception.ResourceNotFoundException;
import com.shiv.chat_bakend.model.UserEn;
import com.shiv.chat_bakend.repository.UserRep;
import com.shiv.chat_bakend.security.JwtService;
import com.shiv.chat_bakend.security.PasswordPolicyValidator;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

@Service
@Slf4j
public class AccountSecurityService {

    public static final String GENERIC_RESET_INIT_MESSAGE =
            "If an eligible account matches that identifier, enter your 6-digit Google Authenticator code or a recovery code along with your new password.";
    public static final String GENERIC_RESET_FAILURE_MESSAGE =
            "Invalid verification details or password reset request.";

    private final UserRep userRep;
    private final TotpService totpService;
    private final SecretEncryptionService secretEncryptionService;
    private final RecoveryCodeService recoveryCodeService;
    private final RateLimiterService rateLimiterService;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    private final int enrollmentTtlMinutes;
    private final int totpMaxAttempts;
    private final long totpWindowSeconds;
    private final int resetMaxAttempts;
    private final long resetWindowSeconds;

    public AccountSecurityService(
            UserRep userRep,
            TotpService totpService,
            SecretEncryptionService secretEncryptionService,
            RecoveryCodeService recoveryCodeService,
            RateLimiterService rateLimiterService,
            JwtService jwtService,
            PasswordEncoder passwordEncoder,
            @Value("${totp.enrollment-ttl-minutes:30}") int enrollmentTtlMinutes,
            @Value("${security.rate-limit.totp.max-attempts:5}") int totpMaxAttempts,
            @Value("${security.rate-limit.totp.window-seconds:300}") long totpWindowSeconds,
            @Value("${security.rate-limit.reset.max-attempts:5}") int resetMaxAttempts,
            @Value("${security.rate-limit.reset.window-seconds:600}") long resetWindowSeconds
    ) {
        this.userRep = userRep;
        this.totpService = totpService;
        this.secretEncryptionService = secretEncryptionService;
        this.recoveryCodeService = recoveryCodeService;
        this.rateLimiterService = rateLimiterService;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.enrollmentTtlMinutes = Math.max(5, enrollmentTtlMinutes);
        this.totpMaxAttempts = Math.max(1, totpMaxAttempts);
        this.totpWindowSeconds = Math.max(10L, totpWindowSeconds);
        this.resetMaxAttempts = Math.max(1, resetMaxAttempts);
        this.resetWindowSeconds = Math.max(10L, resetWindowSeconds);
    }

    /**
     * Step 2 of new-user registration: verifies the initial 6-digit TOTP code using
     * the signed single-purpose enrollment token, atomically activates the account,
     * and returns single-use recovery codes once.
     */
    @Transactional
    public RecoveryCodesResDto confirmRegistrationEnrollment(TotpConfirmReqDto req, String clientIp) {
        String userId = jwtService.validateEnrollmentTokenAndGetUserId(req.getEnrollmentToken());
        rateLimiterService.checkAndRecord("totp-reg", clientIp + ":" + userId, totpMaxAttempts, totpWindowSeconds);

        UserEn user = userRep.findByUserId(userId)
                .orElseThrow(() -> new BadCredentialsException("Invalid or expired enrollment session."));

        if (user.isDeleted() || user.getAccountStatus() != AccountStatusEnum.PENDING_TOTP) {
            throw new DuplicateResourceException("This account enrollment is no longer pending.");
        }

        if (user.getPendingEnrollmentExpiresAt() != null
                && user.getPendingEnrollmentExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Enrollment session has expired. Please contact support or register again.");
        }

        if (user.getEncryptedTotpSecret() == null || user.getEncryptedTotpSecret().isBlank()) {
            throw new IllegalStateException("Authenticator setup is unavailable for this account.");
        }

        String secret = secretEncryptionService.decrypt(user.getEncryptedTotpSecret());
        OptionalLong matchedStepOpt = totpService.verifyAndGetStep(secret, req.getTotpCode(), user.getLastUsedTotpStep());
        if (matchedStepOpt.isEmpty()) {
            throw new BadCredentialsException("Invalid or already used authenticator code.");
        }

        long matchedStep = matchedStepOpt.getAsLong();
        LocalDateTime now = LocalDateTime.now();
        int activated = userRep.activatePendingTotpAccount(user.getId(), matchedStep, now);
        if (activated != 1) {
            throw new BadCredentialsException("Authenticator code could not be verified or was already used.");
        }

        List<String> recoveryCodes = recoveryCodeService.generateAndReplaceCodes(user);
        rateLimiterService.resetBucket("totp-reg", clientIp + ":" + userId);
        log.info("New account TOTP enrollment completed for userId={}", user.getUserId());

        return new RecoveryCodesResDto(
                "Account activated and Google Authenticator enabled. Save these recovery codes safely — they will only be shown once.",
                recoveryCodes
        );
    }

    public AccountSecurityStatusResDto getSecurityStatus(String authenticatedUserId) {
        UserEn user = requireActiveUser(authenticatedUserId);
        long remainingCodes = user.isTotpEnabled()
                ? recoveryCodeService.countRemainingUnused(user.getId())
                : 0L;
        return new AccountSecurityStatusResDto(
                user.getUserId(),
                user.getNickName(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.isPhoneVerified(),
                user.isTotpEnabled(),
                user.getAccountStatus().name(),
                remainingCodes
        );
    }

    /**
     * Initiates Google Authenticator enrollment for an existing authenticated user
     * whose account does not yet have TOTP enabled.
     */
    @Transactional
    public TotpEnrollmentSetupResDto startExistingUserEnrollment(String authenticatedUserId) {
        UserEn user = requireActiveUser(authenticatedUserId);
        if (user.isTotpEnabled()) {
            throw new DuplicateResourceException("Google Authenticator is already enabled on this account.");
        }

        String secret = totpService.generateSecret();
        String encryptedSecret = secretEncryptionService.encrypt(secret);
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(enrollmentTtlMinutes);
        String accountLabel = (user.getEmail() != null && !user.getEmail().isBlank())
                ? user.getEmail()
                : user.getUserId();

        user.setEncryptedTotpSecret(encryptedSecret);
        user.setPendingEnrollmentExpiresAt(expiresAt);
        userRep.save(user);

        String qrDataUri = totpService.generateQrCodeDataUri(accountLabel, secret);
        Instant expiresInstant = expiresAt.atZone(ZoneOffset.systemDefault()).toInstant();
        return new TotpEnrollmentSetupResDto(
                secret,
                qrDataUri,
                totpService.getIssuer(),
                accountLabel,
                expiresInstant
        );
    }

    @Transactional
    public RecoveryCodesResDto confirmExistingUserEnrollment(
            String authenticatedUserId,
            TotpCodeReqDto req,
            String clientIp
    ) {
        UserEn user = requireActiveUser(authenticatedUserId);
        rateLimiterService.checkAndRecord("totp-enroll", clientIp + ":" + user.getUserId(), totpMaxAttempts, totpWindowSeconds);

        if (user.isTotpEnabled()) {
            throw new DuplicateResourceException("Google Authenticator is already enabled on this account.");
        }
        if (user.getEncryptedTotpSecret() == null || user.getEncryptedTotpSecret().isBlank()) {
            throw new IllegalArgumentException("Please start authenticator setup first.");
        }
        if (user.getPendingEnrollmentExpiresAt() != null
                && user.getPendingEnrollmentExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Authenticator setup session expired. Please generate a new QR code.");
        }

        String secret = secretEncryptionService.decrypt(user.getEncryptedTotpSecret());
        OptionalLong matchedStepOpt = totpService.verifyAndGetStep(secret, req.getTotpCode(), user.getLastUsedTotpStep());
        if (matchedStepOpt.isEmpty()) {
            throw new BadCredentialsException("Invalid or already used authenticator code.");
        }

        int updated = userRep.confirmExistingUserTotp(user.getId(), matchedStepOpt.getAsLong(), LocalDateTime.now());
        if (updated != 1) {
            throw new BadCredentialsException("Authenticator code could not be verified or was already used.");
        }

        List<String> recoveryCodes = recoveryCodeService.generateAndReplaceCodes(user);
        rateLimiterService.resetBucket("totp-enroll", clientIp + ":" + user.getUserId());
        log.info("Existing account TOTP enrollment completed for userId={}", user.getUserId());

        return new RecoveryCodesResDto(
                "Google Authenticator enabled. Save these recovery codes safely — they will only be shown once.",
                recoveryCodes
        );
    }

    @Transactional
    public Map<String, String> changePassword(
            String authenticatedUserId,
            PasswordChangeReqDto req,
            String clientIp
    ) {
        UserEn user = requireActiveUser(authenticatedUserId);
        rateLimiterService.checkAndRecord("pw-change", clientIp + ":" + user.getUserId(), totpMaxAttempts, totpWindowSeconds);

        if (!user.isTotpEnabled() || user.getEncryptedTotpSecret() == null) {
            throw new AccessDeniedException("Please enable Google Authenticator before changing your password.");
        }

        PasswordPolicyValidator.validate(req.getNewPassword(), req.getConfirmPassword());

        if (!passwordEncoder.matches(req.getCurrentPassword(), user.getPassword())) {
            throw new BadCredentialsException("Current password is incorrect.");
        }

        if (passwordEncoder.matches(req.getNewPassword(), user.getPassword())) {
            throw new IllegalArgumentException("New password must be different from your current password.");
        }

        String secret = secretEncryptionService.decrypt(user.getEncryptedTotpSecret());
        OptionalLong matchedStepOpt = totpService.verifyAndGetStep(secret, req.getTotpCode(), user.getLastUsedTotpStep());
        if (matchedStepOpt.isEmpty()) {
            throw new BadCredentialsException("Invalid or already used authenticator code.");
        }

        String newHash = passwordEncoder.encode(req.getNewPassword());
        int updated = userRep.consumeTotpStepAndUpdatePassword(user.getId(), matchedStepOpt.getAsLong(), newHash);
        if (updated != 1) {
            throw new BadCredentialsException("Authenticator code was already used. Please wait for the next code.");
        }

        rateLimiterService.resetBucket("pw-change", clientIp + ":" + user.getUserId());
        log.info("Password changed for userId={} (existing sessions invalidated)", user.getUserId());
        return Map.of("message", "Password changed successfully. Please sign in again with your new password.");
    }

    public Map<String, String> initiatePasswordReset(PasswordResetInitReqDto req, String clientIp) {
        String normalizedIdentifier = req.getIdentifier().trim().toLowerCase(Locale.ROOT);
        rateLimiterService.checkAndRecord("pw-reset-init", clientIp + ":" + normalizedIdentifier, resetMaxAttempts, resetWindowSeconds);
        // Intentionally uniform response regardless of whether account exists or has TOTP enabled
        return Map.of("message", GENERIC_RESET_INIT_MESSAGE);
    }

    @Transactional
    public Map<String, String> completePasswordReset(PasswordResetCompleteReqDto req, String clientIp) {
        String identifier = req.getIdentifier().trim();
        String rateKey = clientIp + ":" + identifier.toLowerCase(Locale.ROOT);
        rateLimiterService.checkAndRecord("pw-reset", rateKey, resetMaxAttempts, resetWindowSeconds);

        boolean hasTotp = req.getTotpCode() != null && !req.getTotpCode().isBlank();
        boolean hasRecovery = req.getRecoveryCode() != null && !req.getRecoveryCode().isBlank();
        if (hasTotp == hasRecovery) {
            throw new IllegalArgumentException("Provide either a 6-digit Google Authenticator code or a single recovery code.");
        }

        PasswordPolicyValidator.validate(req.getNewPassword(), req.getConfirmPassword());

        Optional<UserEn> userOpt = identifier.contains("@")
                ? userRep.findByEmailIgnoreCase(identifier.toLowerCase(Locale.ROOT))
                : userRep.findByUserId(identifier);

        if (userOpt.isEmpty()) {
            throw new BadCredentialsException(GENERIC_RESET_FAILURE_MESSAGE);
        }
        UserEn user = userOpt.get();
        if (user.isDeleted() || !user.isActive() || !user.isTotpEnabled() || user.getEncryptedTotpSecret() == null) {
            throw new BadCredentialsException(GENERIC_RESET_FAILURE_MESSAGE);
        }

        if (passwordEncoder.matches(req.getNewPassword(), user.getPassword())) {
            throw new IllegalArgumentException("New password must be different from your current password.");
        }

        String newHash = passwordEncoder.encode(req.getNewPassword());
        if (hasTotp) {
            String secret = secretEncryptionService.decrypt(user.getEncryptedTotpSecret());
            OptionalLong matchedStepOpt = totpService.verifyAndGetStep(secret, req.getTotpCode(), user.getLastUsedTotpStep());
            if (matchedStepOpt.isEmpty()) {
                throw new BadCredentialsException(GENERIC_RESET_FAILURE_MESSAGE);
            }
            int updated = userRep.consumeTotpStepAndUpdatePassword(user.getId(), matchedStepOpt.getAsLong(), newHash);
            if (updated != 1) {
                throw new BadCredentialsException(GENERIC_RESET_FAILURE_MESSAGE);
            }
        } else {
            boolean consumed = recoveryCodeService.consumeRecoveryCode(user.getId(), req.getRecoveryCode());
            if (!consumed) {
                throw new BadCredentialsException(GENERIC_RESET_FAILURE_MESSAGE);
            }
            int updated = userRep.updatePasswordAndIncrementTokenVersion(user.getId(), newHash);
            if (updated != 1) {
                throw new BadCredentialsException(GENERIC_RESET_FAILURE_MESSAGE);
            }
        }

        rateLimiterService.resetBucket("pw-reset", rateKey);
        log.info("Password reset completed for userId={} (existing sessions invalidated)", user.getUserId());
        return Map.of("message", "Password reset successfully. Please sign in with your new password.");
    }

    @Transactional
    public RecoveryCodesResDto regenerateRecoveryCodes(
            String authenticatedUserId,
            TotpCodeReqDto req,
            String clientIp
    ) {
        UserEn user = requireActiveUser(authenticatedUserId);
        rateLimiterService.checkAndRecord("recovery-regen", clientIp + ":" + user.getUserId(), totpMaxAttempts, totpWindowSeconds);

        if (!user.isTotpEnabled() || user.getEncryptedTotpSecret() == null) {
            throw new AccessDeniedException("Please enable Google Authenticator before regenerating recovery codes.");
        }

        String secret = secretEncryptionService.decrypt(user.getEncryptedTotpSecret());
        OptionalLong matchedStepOpt = totpService.verifyAndGetStep(secret, req.getTotpCode(), user.getLastUsedTotpStep());
        if (matchedStepOpt.isEmpty()) {
            throw new BadCredentialsException("Invalid or already used authenticator code.");
        }

        int updated = userRep.consumeTotpStep(user.getId(), matchedStepOpt.getAsLong());
        if (updated != 1) {
            throw new BadCredentialsException("Authenticator code was already used. Please wait for the next code.");
        }

        List<String> codes = recoveryCodeService.generateAndReplaceCodes(user);
        rateLimiterService.resetBucket("recovery-regen", clientIp + ":" + user.getUserId());
        log.info("Recovery codes regenerated for userId={}", user.getUserId());

        return new RecoveryCodesResDto(
                "New recovery codes generated. All previous codes have been invalidated. Save these safely — they will only be shown once.",
                codes
        );
    }

    private UserEn requireActiveUser(String authenticatedUserId) {
        if (authenticatedUserId == null || authenticatedUserId.isBlank()) {
            throw new BadCredentialsException("Authentication is required.");
        }
        return userRep.findByUserIdAndIsActiveTrueAndDeletedFalse(authenticatedUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
    }
}
