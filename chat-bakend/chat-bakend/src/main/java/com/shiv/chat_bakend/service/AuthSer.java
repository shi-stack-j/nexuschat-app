package com.shiv.chat_bakend.service;

import com.shiv.chat_bakend.dto.auth.LogReqDto;
import com.shiv.chat_bakend.dto.auth.LogResDto;
import com.shiv.chat_bakend.dto.auth.RegisterInitResDto;
import com.shiv.chat_bakend.dto.auth.RegisterReqDto;
import com.shiv.chat_bakend.enums.AccountStatusEnum;
import com.shiv.chat_bakend.enums.RoleEnum;
import com.shiv.chat_bakend.exception.DuplicateResourceException;
import com.shiv.chat_bakend.exception.GlobalExceptionHandler;
import com.shiv.chat_bakend.mapper.LoginMapper;
import com.shiv.chat_bakend.model.UserEn;
import com.shiv.chat_bakend.repository.UserRep;
import com.shiv.chat_bakend.security.CustomUserDetails;
import com.shiv.chat_bakend.security.JwtService;
import com.shiv.chat_bakend.security.PasswordPolicyValidator;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Optional;

@Service
public class AuthSer {

    @Autowired
    private UserRep userRep;

    @Autowired
    private AuthenticationManager authenticationManager;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private OnlinePresenceSer onlinePresenceSer;
    @Autowired
    private PhoneNumberService phoneNumberService;
    @Autowired
    private TotpService totpService;
    @Autowired
    private SecretEncryptionService secretEncryptionService;
    @Autowired
    private RateLimiterService rateLimiterService;

    @Value("${totp.enrollment-ttl-minutes:30}")
    private int enrollmentTtlMinutes = 30;
    @Value("${security.rate-limit.register.max-attempts:10}")
    private int registerMaxAttempts = 10;
    @Value("${security.rate-limit.register.window-seconds:300}")
    private long registerWindowSeconds = 300;

    public ResponseEntity<?> login(LogReqDto loginDetails, HttpServletRequest servletRequest) {
        String identifier = loginDetails.getUserId();
        String password = loginDetails.getPassword();
        if (identifier == null || identifier.isBlank() || password == null || password.isBlank()) {
            throw new BadCredentialsException("Invalid user ID or password.");
        }
        String trimmedIdentifier = identifier.trim();

        // Check online presence against the resolved canonical userId
        String canonicalUserId = trimmedIdentifier;
        if (trimmedIdentifier.contains("@")) {
            Optional<UserEn> byEmail = userRep.findByEmailIgnoreCase(trimmedIdentifier.toLowerCase(Locale.ROOT));
            if (byEmail.isPresent()) {
                canonicalUserId = byEmail.get().getUserId();
            }
        }
        boolean isOnline = onlinePresenceSer.isOnline(canonicalUserId);
        if (isOnline) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body("Already loggedIn plz logout first to logIn again....");
        }

        UsernamePasswordAuthenticationToken authToken =
                new UsernamePasswordAuthenticationToken(trimmedIdentifier, password);
        Authentication authentication = authenticationManager.authenticate(authToken);
        String jwtToken = jwtService.generateToken((CustomUserDetails) authentication.getPrincipal());
        SecurityContextHolder.getContext().setAuthentication(authentication);
        LogResDto logResDto = LoginMapper.logResDto(jwtToken);
        return ResponseEntity.ok(logResDto);
    }

    @Transactional
    public ResponseEntity<?> register(RegisterReqDto registerDetails) {
        return register(registerDetails, "unknown");
    }

    @Transactional
    public ResponseEntity<RegisterInitResDto> register(RegisterReqDto registerDetails, String clientIp) {
        if (registerDetails == null) {
            throw new IllegalArgumentException("Registration details are required.");
        }

        rateLimiterService.checkAndRecord("register", clientIp, registerMaxAttempts, registerWindowSeconds);

        String userId = registerDetails.getUserId() == null ? null : registerDetails.getUserId().trim();
        String fullName = registerDetails.resolvedFullName();
        String rawEmail = registerDetails.getEmail() == null ? null : registerDetails.getEmail().trim();
        String password = registerDetails.getPassword();
        String confirmPassword = registerDetails.getConfirmPassword();

        if (userId == null || userId.length() < 4 || userId.length() > 20 || !userId.matches("^[A-Za-z0-9_]+$")) {
            throw new IllegalArgumentException("User ID must be 4-20 characters using only letters, numbers, and underscores.");
        }
        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("Full name is required.");
        }
        if (rawEmail == null || rawEmail.isBlank()) {
            throw new IllegalArgumentException("Email address is required.");
        }

        String normalizedEmail = rawEmail.toLowerCase(Locale.ROOT);
        String normalizedPhone = phoneNumberService.validateAndNormalizeIndianMobile(registerDetails.getPhoneNumber());
        PasswordPolicyValidator.validate(password, confirmPassword);

        if (userRep.existsByUserId(userId)) {
            throw new DuplicateResourceException(GlobalExceptionHandler.DUPLICATE_USER_ID_MESSAGE);
        }
        if (userRep.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException(GlobalExceptionHandler.DUPLICATE_EMAIL_MESSAGE);
        }
        if (userRep.existsByPhoneNumber(normalizedPhone)) {
            throw new DuplicateResourceException(GlobalExceptionHandler.DUPLICATE_PHONE_MESSAGE);
        }

        String totpSecret = totpService.generateSecret();
        String encryptedTotpSecret = secretEncryptionService.encrypt(totpSecret);
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(Math.max(5, enrollmentTtlMinutes));

        UserEn userEn = new UserEn();
        userEn.setUserId(userId);
        userEn.setNickName(fullName);
        userEn.setEmail(normalizedEmail);
        userEn.setPhoneNumber(normalizedPhone);
        userEn.setPhoneVerified(false); // libphonenumber does not verify ownership
        userEn.setPassword(passwordEncoder.encode(password));
        userEn.setAvatarUrl(registerDetails.getAvatarUrl() != null ? registerDetails.getAvatarUrl() : "");
        userEn.setRole(RoleEnum.USER_ROLE);
        userEn.setAccountStatus(AccountStatusEnum.PENDING_TOTP);
        userEn.setActive(false); // Must confirm Google Authenticator before account activates
        userEn.setTotpEnabled(false);
        userEn.setEncryptedTotpSecret(encryptedTotpSecret);
        userEn.setPendingEnrollmentExpiresAt(expiresAt);
        userEn.setTokenVersion(0L);

        try {
            userRep.saveAndFlush(userEn);
        } catch (DataIntegrityViolationException ex) {
            if (GlobalExceptionHandler.isUserIdUniqueConstraintViolation(ex)) {
                throw new DuplicateResourceException(GlobalExceptionHandler.DUPLICATE_USER_ID_MESSAGE, ex);
            }
            if (GlobalExceptionHandler.isEmailUniqueConstraintViolation(ex)) {
                throw new DuplicateResourceException(GlobalExceptionHandler.DUPLICATE_EMAIL_MESSAGE, ex);
            }
            if (GlobalExceptionHandler.isPhoneUniqueConstraintViolation(ex)) {
                throw new DuplicateResourceException(GlobalExceptionHandler.DUPLICATE_PHONE_MESSAGE, ex);
            }
            throw ex;
        }

        String enrollmentToken = jwtService.generateEnrollmentToken(userId, Math.max(5, enrollmentTtlMinutes));
        String qrCodeDataUri = totpService.generateQrCodeDataUri(normalizedEmail, totpSecret);
        Instant expiresInstant = expiresAt.atZone(ZoneOffset.systemDefault()).toInstant();

        RegisterInitResDto response = new RegisterInitResDto(
                AccountStatusEnum.PENDING_TOTP.name(),
                enrollmentToken,
                totpSecret,
                qrCodeDataUri,
                totpService.getIssuer(),
                normalizedEmail,
                expiresInstant,
                "Scan the QR code in Google Authenticator and enter the 6-digit code to activate your account."
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
