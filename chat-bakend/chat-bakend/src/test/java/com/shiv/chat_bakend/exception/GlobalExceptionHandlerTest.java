package com.shiv.chat_bakend.exception;

import com.shiv.chat_bakend.dto.auth.RegisterInitResDto;
import com.shiv.chat_bakend.dto.auth.RegisterReqDto;
import com.shiv.chat_bakend.dto.error.ApiErrorResponse;
import com.shiv.chat_bakend.model.UserEn;
import com.shiv.chat_bakend.repository.UserRep;
import com.shiv.chat_bakend.security.JwtService;
import com.shiv.chat_bakend.service.AuthSer;
import com.shiv.chat_bakend.service.PhoneNumberService;
import com.shiv.chat_bakend.service.RateLimiterService;
import com.shiv.chat_bakend.service.SecretEncryptionService;
import com.shiv.chat_bakend.service.TotpService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.nio.charset.StandardCharsets;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Mock
    private UserRep userRep;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private PhoneNumberService phoneNumberService;
    @Mock
    private TotpService totpService;
    @Mock
    private SecretEncryptionService secretEncryptionService;
    @Mock
    private RateLimiterService rateLimiterService;
    @Mock
    private JwtService jwtService;

    @InjectMocks
    private AuthSer authSer;

    private static MockHttpServletRequest request(String uri) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRequestURI(uri);
        return req;
    }

    private static DataIntegrityViolationException mysqlIntegrityException(String message, int errorCode, String constraintName) {
        SQLIntegrityConstraintViolationException sqlEx =
                new SQLIntegrityConstraintViolationException(message, "23000", errorCode);
        org.hibernate.exception.ConstraintViolationException hibEx =
                new org.hibernate.exception.ConstraintViolationException(message, sqlEx, constraintName);
        return new DataIntegrityViolationException("could not execute statement", hibEx);
    }

    private static RegisterReqDto newRegisterDto(String userId) {
        RegisterReqDto dto = new RegisterReqDto();
        dto.setUserId(userId);
        dto.setFullName("Alice Sharma");
        dto.setEmail("alice@example.com");
        dto.setPhoneNumber("9876543210");
        dto.setPassword("StrongPass@123");
        dto.setConfirmPassword("StrongPass@123");
        return dto;
    }

    @Test
    void mapsNamedAndGeneratedUserIdEmailAndPhoneUniqueConstraintsTo409() {
        DataIntegrityViolationException namedUser = mysqlIntegrityException(
                "Duplicate entry 'alice' for key 'user_en.uk_user_en_user_id'",
                1062,
                "user_en.uk_user_en_user_id"
        );
        ResponseEntity<ApiErrorResponse> r1 =
                handler.handleDataIntegrityViolation(namedUser, request("/chat-app/v1/auth/register"));
        assertEquals(HttpStatus.CONFLICT, r1.getStatusCode());
        assertEquals("This user ID is already registered.", r1.getBody().message());

        DataIntegrityViolationException autoUser = mysqlIntegrityException(
                "Duplicate entry 's1234' for key 'user_en.UKeejhwyv8cdmn99v4uo6t6qhfh'",
                1062,
                "user_en.UKeejhwyv8cdmn99v4uo6t6qhfh"
        );
        assertEquals("This user ID is already registered.",
                handler.handleDataIntegrityViolation(autoUser, request("/chat-app/v1/auth/register")).getBody().message());

        DataIntegrityViolationException dupEmail = mysqlIntegrityException(
                "Duplicate entry 'alice@example.com' for key 'user_en.uk_user_en_email'",
                1062,
                "user_en.uk_user_en_email"
        );
        assertEquals("This email address is already registered.",
                handler.handleDataIntegrityViolation(dupEmail, request("/chat-app/v1/auth/register")).getBody().message());

        DataIntegrityViolationException dupPhone = mysqlIntegrityException(
                "Duplicate entry '+919876543210' for key 'user_en.uk_user_en_phone_number'",
                1062,
                "user_en.uk_user_en_phone_number"
        );
        assertEquals("This mobile number is already registered.",
                handler.handleDataIntegrityViolation(dupPhone, request("/chat-app/v1/auth/register")).getBody().message());
    }

    @Test
    void doesNotMisclassifyUnrelatedIntegrityViolationsAsDuplicateUserId() {
        DataIntegrityViolationException convDup = mysqlIntegrityException(
                "Duplicate entry '1-2' for key 'conversation_en.uk_conversation_user_pair'",
                1062,
                "conversation_en.uk_conversation_user_pair"
        );
        assertEquals("This conversation already exists.",
                handler.handleDataIntegrityViolation(convDup, request("/chat-app/v1/conversation/create")).getBody().message());

        DataIntegrityViolationException primaryDup = mysqlIntegrityException(
                "Duplicate entry '1' for key 'user_en.PRIMARY'",
                1062,
                "user_en.PRIMARY"
        );
        assertNotEquals("This user ID is already registered.",
                handler.handleDataIntegrityViolation(primaryDup, request("/chat-app/v1/auth/register")).getBody().message());

        DataIntegrityViolationException notNull = mysqlIntegrityException(
                "Column 'nick_name' cannot be null",
                1048,
                null
        );
        ResponseEntity<ApiErrorResponse> notNullResp =
                handler.handleDataIntegrityViolation(notNull, request("/chat-app/v1/auth/register"));
        assertEquals(HttpStatus.BAD_REQUEST, notNullResp.getStatusCode());
        assertEquals("Invalid or incomplete data provided.", notNullResp.getBody().message());
    }

    @Test
    void handlesValidationRateLimitSecurityAndUnexpectedExceptionsSafely() throws Exception {
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new RegisterReqDto(), "registerReqDto");
        binding.addError(new FieldError("registerReqDto", "userId", "User ID is required."));
        MethodParameter param = new MethodParameter(
                GlobalExceptionHandlerTest.class.getDeclaredMethod("dummyTarget", RegisterReqDto.class), 0);
        ResponseEntity<ApiErrorResponse> validationResp = handler.handleMethodArgumentNotValid(
                new MethodArgumentNotValidException(param, binding), request("/chat-app/v1/auth/register"));
        assertEquals(HttpStatus.BAD_REQUEST, validationResp.getStatusCode());
        assertEquals("User ID is required.", validationResp.getBody().message());

        @SuppressWarnings("unchecked")
        ConstraintViolation<Object> violation = mock(ConstraintViolation.class);
        when(violation.getMessage()).thenReturn("Value must not be blank");
        assertEquals(HttpStatus.BAD_REQUEST,
                handler.handleConstraintViolation(new ConstraintViolationException(Set.of(violation)), request("/x")).getStatusCode());

        HttpMessageNotReadableException unreadable = new HttpMessageNotReadableException(
                "JSON parse error",
                new MockHttpInputMessage("{bad".getBytes(StandardCharsets.UTF_8)));
        assertEquals(HttpStatus.BAD_REQUEST,
                handler.handleHttpMessageNotReadable(unreadable, request("/chat-app/v1/auth/register")).getStatusCode());

        assertEquals(HttpStatus.TOO_MANY_REQUESTS,
                handler.handleRateLimitExceeded(new RateLimitExceededException("Too many attempts."), request("/auth/login")).getStatusCode());

        assertEquals(HttpStatus.FORBIDDEN,
                handler.handleAccessDenied(new AccessDeniedException("internal"), request("/x")).getStatusCode());

        assertEquals(HttpStatus.UNAUTHORIZED,
                handler.handleAuthenticationException(new BadCredentialsException("bad"), request("/auth/login")).getStatusCode());

        assertEquals(HttpStatus.UNAUTHORIZED,
                handler.handleAuthenticationException(new DisabledException("disabled"), request("/auth/login")).getStatusCode());

        ResponseEntity<ApiErrorResponse> serverError = handler.handleUnexpectedException(
                new RuntimeException("SELECT * FROM user_en WHERE password='secret'"),
                request("/chat-app/v1/auth/register"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, serverError.getStatusCode());
        assertFalse(serverError.getBody().message().contains("SELECT"));
    }

    @Test
    void authSerRegisterHandlesPreCheckRaceDuplicateUnrelatedIntegrityAndPendingTotpSuccess() {
        when(phoneNumberService.validateAndNormalizeIndianMobile("9876543210")).thenReturn("+919876543210");

        // 1. Pre-check catches existing user without encoding password or saving
        when(userRep.existsByUserId("alice_01")).thenReturn(true);
        assertThrows(DuplicateResourceException.class, () -> authSer.register(newRegisterDto("alice_01"), "127.0.0.1"));
        verifyNoInteractions(passwordEncoder);

        // 2. Concurrent race: pre-check returns false, DB throws duplicate user_id constraint
        when(userRep.existsByUserId("alice_01")).thenReturn(false);
        when(userRep.existsByEmailIgnoreCase("alice@example.com")).thenReturn(false);
        when(userRep.existsByPhoneNumber("+919876543210")).thenReturn(false);
        when(totpService.generateSecret()).thenReturn("SECRETBASE32");
        when(secretEncryptionService.encrypt("SECRETBASE32")).thenReturn("v1:iv:ct");
        when(passwordEncoder.encode("StrongPass@123")).thenReturn("hashed");
        when(userRep.saveAndFlush(any(UserEn.class))).thenThrow(mysqlIntegrityException(
                "Duplicate entry 'alice_01' for key 'user_en.UKeejhwyv8cdmn99v4uo6t6qhfh'",
                1062,
                "user_en.UKeejhwyv8cdmn99v4uo6t6qhfh"
        ));
        assertThrows(DuplicateResourceException.class, () -> authSer.register(newRegisterDto("alice_01"), "127.0.0.1"));

        // 3. Unrelated integrity violation rethrown untouched
        DataIntegrityViolationException notNull = mysqlIntegrityException("Column 'nick_name' cannot be null", 1048, null);
        when(userRep.saveAndFlush(any(UserEn.class))).thenThrow(notNull);
        assertSame(notNull, assertThrows(DataIntegrityViolationException.class,
                () -> authSer.register(newRegisterDto("alice_01"), "127.0.0.1")));

        // 4. Successful registration initializes PENDING_TOTP account
        when(userRep.saveAndFlush(any(UserEn.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jwtService.generateEnrollmentToken(eq("alice_01"), anyInt())).thenReturn("enroll-jwt");
        when(totpService.generateQrCodeDataUri("alice@example.com", "SECRETBASE32")).thenReturn("data:image/png;base64,abc");
        when(totpService.getIssuer()).thenReturn("NexusChat");

        ResponseEntity<RegisterInitResDto> created = authSer.register(newRegisterDto("alice_01"), "127.0.0.1");
        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        assertEquals("PENDING_TOTP", created.getBody().status());
        assertEquals("enroll-jwt", created.getBody().enrollmentToken());
    }

    @SuppressWarnings("unused")
    private void dummyTarget(RegisterReqDto dto) {}
}
