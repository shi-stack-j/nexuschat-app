package com.shiv.chat_bakend.security;

import com.shiv.chat_bakend.configuration.CorsConfig;
import com.shiv.chat_bakend.configuration.SecurityConfig;
import com.shiv.chat_bakend.controller.AccountSecurityCon;
import com.shiv.chat_bakend.controller.AuthCon;
import com.shiv.chat_bakend.dto.auth.LogResDto;
import com.shiv.chat_bakend.dto.auth.RegisterInitResDto;
import com.shiv.chat_bakend.dto.auth.RegisterReqDto;
import com.shiv.chat_bakend.exception.DuplicateResourceException;
import com.shiv.chat_bakend.exception.GlobalExceptionHandler;
import com.shiv.chat_bakend.service.AccountSecurityService;
import com.shiv.chat_bakend.service.AuthSer;
import jakarta.servlet.DispatcherType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {AuthCon.class, AccountSecurityCon.class})
@Import({CorsConfig.class, SecurityConfig.class, JwtFilter.class, GlobalExceptionHandler.class})
class AuthExceptionSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthSer authSer;

    @MockitoBean
    private AccountSecurityService accountSecurityService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    private static final String VALID_REGISTER_JSON = """
            {
              "userId": "alice_01",
              "fullName": "Alice Sharma",
              "email": "alice@example.com",
              "phoneNumber": "9876543210",
              "password": "StrongPassword@1",
              "confirmPassword": "StrongPassword@1"
            }
            """;

    @Test
    void duplicateRegistrationReturns409JsonInsteadOf403() throws Exception {
        when(authSer.register(any(RegisterReqDto.class), anyString()))
                .thenThrow(new DuplicateResourceException("This user ID is already registered."));

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REGISTER_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("This user ID is already registered."));
    }

    @Test
    void validationFailureOnRegisterReturns400WithErrors() throws Exception {
        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "a!",
                                  "fullName": "Alice",
                                  "email": "bad-email",
                                  "phoneNumber": "",
                                  "password": "short",
                                  "confirmPassword": "short"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    void unhandledExceptionOnRegisterReturnsSafe500JsonInsteadOf403() throws Exception {
        when(authSer.register(any(RegisterReqDto.class), anyString()))
                .thenThrow(new RuntimeException("SELECT * FROM user_en"));

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REGISTER_JSON))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message").value("Something went wrong on the server. Please try again later."));
    }

    @Test
    void badCredentialsOnLoginReturns401Json() throws Exception {
        when(authSer.login(any(), any()))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "alice_01",
                                  "password": "WrongPassword@1"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Invalid user ID or password."));
    }

    @Test
    void successfulRegisterAndLoginReturnExpectedContracts() throws Exception {
        RegisterInitResDto initDto = new RegisterInitResDto(
                "PENDING_TOTP", "enroll-token", "SECRET", "data:image/png;base64,abc",
                "NexusChat", "alice@example.com", Instant.now().plusSeconds(1800), "Scan QR"
        );
        doReturn(ResponseEntity.status(HttpStatus.CREATED).body(initDto))
                .when(authSer).register(any(RegisterReqDto.class), anyString());

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REGISTER_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_TOTP"))
                .andExpect(jsonPath("$.enrollmentToken").value("enroll-token"));

        LogResDto tokenDto = new LogResDto();
        tokenDto.setJwtToken("mock-jwt-token");
        doReturn(ResponseEntity.ok(tokenDto)).when(authSer).login(any(), any());

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "alice_01",
                                  "password": "StrongPassword@1"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jwtToken").value("mock-jwt-token"));
    }

    @Test
    void internalErrorDispatchIsPermittedForAnonymousRequests() throws Exception {
        mockMvc.perform(post("/error")
                        .with(req -> {
                            req.setDispatcherType(DispatcherType.ERROR);
                            return req;
                        }))
                .andExpect(status().is(org.hamcrest.Matchers.not(403)));
    }

    @Test
    void unauthenticatedAccountSecurityEndpointsReturn401Json() throws Exception {
        mockMvc.perform(get("/account/security/status"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(post("/account/security/password/change")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(post("/account/security/totp/enroll"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void accessDeniedReturns403Json() throws Exception {
        when(authSer.register(any(RegisterReqDto.class), anyString()))
                .thenThrow(new AccessDeniedException("Denied"));

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REGISTER_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }
}
