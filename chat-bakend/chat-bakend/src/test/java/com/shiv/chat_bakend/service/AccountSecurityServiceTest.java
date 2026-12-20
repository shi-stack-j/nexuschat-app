package com.shiv.chat_bakend.service;

import com.shiv.chat_bakend.dto.auth.*;
import com.shiv.chat_bakend.enums.AccountStatusEnum;
import com.shiv.chat_bakend.exception.DuplicateResourceException;
import com.shiv.chat_bakend.exception.RateLimitExceededException;
import com.shiv.chat_bakend.model.RecoveryCodeEn;
import com.shiv.chat_bakend.model.UserEn;
import com.shiv.chat_bakend.repository.RecoveryCodeRepo;
import com.shiv.chat_bakend.repository.UserRep;
import com.shiv.chat_bakend.security.JwtService;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.HashingAlgorithm;
import dev.samstevens.totp.qr.ZxingPngQrGenerator;
import dev.samstevens.totp.secret.DefaultSecretGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AccountSecurityServiceTest {

    private UserRep userRep;
    private RecoveryCodeRepo recoveryCodeRepo;
    private SecretEncryptionService crypto;
    private TotpService totpService;
    private RecoveryCodeService recoveryCodeService;
    private RateLimiterService rateLimiter;
    private JwtService jwtService;
    private PasswordEncoder passwordEncoder;
    private AccountSecurityService securityService;
    private AuthSer authSer;
    private DefaultCodeGenerator codeGenerator;
    private AtomicLong clockSeconds;

    @BeforeEach
    void setUp() {
        userRep = mock(UserRep.class);
        recoveryCodeRepo = mock(RecoveryCodeRepo.class);
        byte[] key = new byte[32];
        for (int i = 0; i < key.length; i++) key[i] = (byte) (i + 7);
        crypto = new SecretEncryptionService(Base64.getEncoder().encodeToString(key));
        clockSeconds = new AtomicLong(1_700_000_000L);
        codeGenerator = new DefaultCodeGenerator(HashingAlgorithm.SHA1, 6);
        totpService = new TotpService(
                new DefaultSecretGenerator(32),
                codeGenerator,
                clockSeconds::get,
                new ZxingPngQrGenerator(),
                "NexusChat",
                1
        );
        recoveryCodeService = new RecoveryCodeService(recoveryCodeRepo, crypto);
        rateLimiter = new RateLimiterService(1000);
        jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "secret", Base64.getEncoder().encodeToString(key));
        ReflectionTestUtils.setField(jwtService, "expirationTime", Duration.ofMinutes(20));
        passwordEncoder = new BCryptPasswordEncoder(4);

        securityService = new AccountSecurityService(
                userRep, totpService, crypto, recoveryCodeService, rateLimiter, jwtService, passwordEncoder,
                30, 5, 300, 3, 300
        );

        authSer = new AuthSer();
        ReflectionTestUtils.setField(authSer, "userRep", userRep);
        ReflectionTestUtils.setField(authSer, "jwtService", jwtService);
        ReflectionTestUtils.setField(authSer, "passwordEncoder", passwordEncoder);
        ReflectionTestUtils.setField(authSer, "phoneNumberService", new PhoneNumberService());
        ReflectionTestUtils.setField(authSer, "totpService", totpService);
        ReflectionTestUtils.setField(authSer, "secretEncryptionService", crypto);
        ReflectionTestUtils.setField(authSer, "rateLimiterService", rateLimiter);
    }

    private RegisterReqDto validRegisterDto() {
        RegisterReqDto dto = new RegisterReqDto();
        dto.setUserId("alice_01");
        dto.setFullName("Alice Sharma");
        dto.setEmail("  Alice@Example.COM ");
        dto.setPhoneNumber("9876543210");
        dto.setPassword("StrongPass@123");
        dto.setConfirmPassword("StrongPass@123");
        return dto;
    }

    @Test
    void registerCreatesPendingAccountWithNormalizedEmailPhoneAndTotpSetup() {
        when(userRep.existsByUserId("alice_01")).thenReturn(false);
        when(userRep.existsByEmailIgnoreCase("alice@example.com")).thenReturn(false);
        when(userRep.existsByPhoneNumber("+919876543210")).thenReturn(false);
        when(userRep.saveAndFlush(any(UserEn.class))).thenAnswer(inv -> {
            UserEn saved = inv.getArgument(0);
            assertEquals("alice@example.com", saved.getEmail());
            assertEquals("+919876543210", saved.getPhoneNumber());
            assertFalse(saved.isPhoneVerified());
            assertFalse(saved.isActive());
            assertFalse(saved.isTotpEnabled());
            assertEquals(AccountStatusEnum.PENDING_TOTP, saved.getAccountStatus());
            assertNotNull(saved.getEncryptedTotpSecret());
            return saved;
        });

        var resp = authSer.register(validRegisterDto(), "127.0.0.1");
        assertEquals(201, resp.getStatusCode().value());
        RegisterInitResDto body = resp.getBody();
        assertNotNull(body);
        assertEquals("PENDING_TOTP", body.status());
        assertEquals("alice@example.com", body.accountLabel());
        assertEquals("NexusChat", body.issuer());
        assertTrue(body.qrCodeDataUri().startsWith("data:image/png;base64,"));
        assertNotNull(body.enrollmentToken());
        assertNotNull(body.manualSetupKey());
    }

    @Test
    void registerRejectsDuplicateEmailPhoneWeakPasswordAndMismatch() {
        when(userRep.existsByUserId("alice_01")).thenReturn(false);
        when(userRep.existsByEmailIgnoreCase("alice@example.com")).thenReturn(true);
        assertThrows(DuplicateResourceException.class, () -> authSer.register(validRegisterDto(), "127.0.0.1"));

        when(userRep.existsByEmailIgnoreCase("alice@example.com")).thenReturn(false);
        when(userRep.existsByPhoneNumber("+919876543210")).thenReturn(true);
        assertThrows(DuplicateResourceException.class, () -> authSer.register(validRegisterDto(), "127.0.0.1"));

        // 3 characters must fail minimum length check
        RegisterReqDto tooShort = validRegisterDto();
        tooShort.setPassword("Aa1");
        tooShort.setConfirmPassword("Aa1");
        assertThrows(IllegalArgumentException.class, () -> authSer.register(tooShort, "127.0.0.1"));

        // Exactly 4 characters meeting complexity requirements must pass minimum length check
        assertDoesNotThrow(() -> com.shiv.chat_bakend.security.PasswordPolicyValidator.validate("Aa1!", "Aa1!"));
        // More than 4 characters meeting complexity requirements must pass
        assertDoesNotThrow(() -> com.shiv.chat_bakend.security.PasswordPolicyValidator.validate("StrongPass@123", "StrongPass@123"));
        // 3 characters fails PasswordPolicyValidator directly
        assertThrows(IllegalArgumentException.class, () -> com.shiv.chat_bakend.security.PasswordPolicyValidator.validate("Aa!", "Aa!"));
        // Missing complexity still fails
        assertThrows(IllegalArgumentException.class, () -> com.shiv.chat_bakend.security.PasswordPolicyValidator.validate("abcd", "abcd"));

        RegisterReqDto mismatch = validRegisterDto();
        mismatch.setConfirmPassword("Different@123");
        assertThrows(IllegalArgumentException.class, () -> authSer.register(mismatch, "127.0.0.1"));

        RegisterReqDto badPhone = validRegisterDto();
        badPhone.setPhoneNumber("12345");
        assertThrows(IllegalArgumentException.class, () -> authSer.register(badPhone, "127.0.0.1"));
    }

    @Test
    void confirmRegistrationTotpActivatesAccountOnceAndRejectsReplay() throws Exception {
        String secret = totpService.generateSecret();
        long step = Math.floorDiv(clockSeconds.get(), 30);
        String code = codeGenerator.generate(secret, step);
        String enrollmentToken = jwtService.generateEnrollmentToken("alice_01", 30);

        UserEn pending = new UserEn();
        pending.setId(42L);
        pending.setUserId("alice_01");
        pending.setAccountStatus(AccountStatusEnum.PENDING_TOTP);
        pending.setActive(false);
        pending.setTotpEnabled(false);
        pending.setEncryptedTotpSecret(crypto.encrypt(secret));
        pending.setPendingEnrollmentExpiresAt(LocalDateTime.now().plusMinutes(20));

        when(userRep.findByUserId("alice_01")).thenReturn(Optional.of(pending));
        when(userRep.activatePendingTotpAccount(eq(42L), eq(step), any())).thenReturn(1);
        when(recoveryCodeRepo.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        TotpConfirmReqDto req = new TotpConfirmReqDto();
        req.setEnrollmentToken(enrollmentToken);
        req.setTotpCode(code);

        RecoveryCodesResDto result = securityService.confirmRegistrationEnrollment(req, "127.0.0.1");
        assertEquals(10, result.recoveryCodes().size());

        // Simulate concurrent replay: atomic update returns 0
        when(userRep.activatePendingTotpAccount(eq(42L), eq(step), any())).thenReturn(0);
        assertThrows(BadCredentialsException.class, () -> securityService.confirmRegistrationEnrollment(req, "127.0.0.1"));
    }

    @Test
    void passwordChangeChecksTotpCurrentPasswordAndSamePassword() throws Exception {
        String secret = totpService.generateSecret();
        long step = Math.floorDiv(clockSeconds.get(), 30);
        String code = codeGenerator.generate(secret, step);

        UserEn user = new UserEn();
        user.setId(1L);
        user.setUserId("alice_01");
        user.setPassword(passwordEncoder.encode("OldStrong@123"));
        user.setActive(true);
        user.setDeleted(false);
        user.setTotpEnabled(false);

        when(userRep.findByUserIdAndIsActiveTrueAndDeletedFalse("alice_01")).thenReturn(Optional.of(user));

        PasswordChangeReqDto req = new PasswordChangeReqDto();
        req.setCurrentPassword("OldStrong@123");
        req.setNewPassword("NewStrong@456");
        req.setConfirmPassword("NewStrong@456");
        req.setTotpCode(code);

        // Missing TOTP enrollment rejected with 403 AccessDeniedException
        assertThrows(AccessDeniedException.class, () -> securityService.changePassword("alice_01", req, "127.0.0.1"));

        user.setTotpEnabled(true);
        user.setEncryptedTotpSecret(crypto.encrypt(secret));

        // Wrong current password rejected
        req.setCurrentPassword("WrongPass@999");
        assertThrows(BadCredentialsException.class, () -> securityService.changePassword("alice_01", req, "127.0.0.1"));

        // Same password rejected
        req.setCurrentPassword("OldStrong@123");
        req.setNewPassword("OldStrong@123");
        req.setConfirmPassword("OldStrong@123");
        assertThrows(IllegalArgumentException.class, () -> securityService.changePassword("alice_01", req, "127.0.0.1"));

        // Valid change succeeds and atomically consumes step + increments token version
        req.setNewPassword("NewStrong@456");
        req.setConfirmPassword("NewStrong@456");
        when(userRep.consumeTotpStepAndUpdatePassword(eq(1L), eq(step), anyString())).thenReturn(1);
        var res = securityService.changePassword("alice_01", req, "127.0.0.1");
        assertTrue(res.get("message").contains("Password changed"));
        verify(userRep, times(1)).consumeTotpStepAndUpdatePassword(eq(1L), eq(step), anyString());
    }

    @Test
    void passwordResetPreventsEnumerationSupportsRecoveryCodeAndEnforcesRateLimit() {
        PasswordResetInitReqDto init = new PasswordResetInitReqDto();
        init.setIdentifier("nobody_here");
        var initResp = securityService.initiatePasswordReset(init, "10.0.0.1");
        assertEquals(AccountSecurityService.GENERIC_RESET_INIT_MESSAGE, initResp.get("message"));

        // Recovery code reset consumes code atomically and rejects reuse
        UserEn user = new UserEn();
        user.setId(5L);
        user.setUserId("bob_01");
        user.setActive(true);
        user.setDeleted(false);
        user.setTotpEnabled(true);
        user.setEncryptedTotpSecret(crypto.encrypt(totpService.generateSecret()));
        user.setPassword(passwordEncoder.encode("OldStrong@123"));

        String rawCode = "ABCD-EFGH-JKLM";
        String hash = crypto.hashRecoveryCode(RecoveryCodeService.normalizeCode(rawCode));
        RecoveryCodeEn codeEntity = RecoveryCodeEn.builder().id(99L).user(user).codeHash(hash).used(false).build();

        when(userRep.findByUserId("bob_01")).thenReturn(Optional.of(user));
        when(recoveryCodeRepo.findByUser_IdAndCodeHash(5L, hash)).thenReturn(Optional.of(codeEntity));
        when(recoveryCodeRepo.markUsedAtomically(eq(99L), any())).thenReturn(1);
        when(userRep.updatePasswordAndIncrementTokenVersion(eq(5L), anyString())).thenReturn(1);

        PasswordResetCompleteReqDto resetReq = new PasswordResetCompleteReqDto();
        resetReq.setIdentifier("bob_01");
        resetReq.setRecoveryCode(rawCode);
        resetReq.setNewPassword("BrandNew@9999");
        resetReq.setConfirmPassword("BrandNew@9999");

        var resetResp = securityService.completePasswordReset(resetReq, "10.0.0.2");
        assertTrue(resetResp.get("message").contains("reset successfully"));

        // Reused recovery code fails atomically
        when(recoveryCodeRepo.markUsedAtomically(eq(99L), any())).thenReturn(0);
        assertThrows(BadCredentialsException.class, () -> securityService.completePasswordReset(resetReq, "10.0.0.2"));

        // Rate limit triggers after configured attempts
        assertThrows(RateLimitExceededException.class, () -> {
            for (int i = 0; i < 4; i++) {
                rateLimiter.checkAndRecord("pw-reset", "10.0.0.9:alice", 3, 300);
            }
        });
    }
}
