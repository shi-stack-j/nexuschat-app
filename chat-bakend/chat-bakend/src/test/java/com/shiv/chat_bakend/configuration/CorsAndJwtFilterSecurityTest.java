package com.shiv.chat_bakend.configuration;

import com.shiv.chat_bakend.controller.AccountSecurityCon;
import com.shiv.chat_bakend.controller.AuthCon;
import com.shiv.chat_bakend.exception.GlobalExceptionHandler;
import com.shiv.chat_bakend.security.CustomUserDetailsService;
import com.shiv.chat_bakend.security.JwtFilter;
import com.shiv.chat_bakend.security.JwtService;
import com.shiv.chat_bakend.service.AccountSecurityService;
import com.shiv.chat_bakend.service.AuthSer;
import io.jsonwebtoken.MalformedJwtException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {AuthCon.class, AccountSecurityCon.class})
@Import({CorsConfig.class, SecurityConfig.class, JwtFilter.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = {
        "app.cors.allowed-origins=https://nexuschat.pages.dev, http://localhost:5173/"
})
class CorsAndJwtFilterSecurityTest {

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

    @Test
    void parseAndValidateOriginsTrimsCommaSeparatedValuesAndRejectsWildcards() {
        List<String> parsed = CorsConfig.parseAndValidateOrigins(" https://app.example.com/ , http://localhost:5173 ");
        assertEquals(List.of("https://app.example.com", "http://localhost:5173"), parsed);

        assertThrows(IllegalStateException.class, () -> CorsConfig.parseAndValidateOrigins("*"));
        assertThrows(IllegalStateException.class, () -> CorsConfig.parseAndValidateOrigins("https://*.example.com"));
        assertThrows(IllegalStateException.class, () -> CorsConfig.parseAndValidateOrigins("   "));
        assertThrows(IllegalStateException.class, () -> CorsConfig.parseAndValidateOrigins(""));
    }

    @Test
    void corsPreflightAllowsConfiguredOriginWithoutJwt() throws Exception {
        mockMvc.perform(options("/account/security/status")
                        .header(HttpHeaders.ORIGIN, "https://nexuschat.pages.dev")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://nexuschat.pages.dev"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    void corsPreflightAllowsLocalhostOriginWithoutJwt() throws Exception {
        mockMvc.perform(options("/auth/login")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    void corsPreflightRejectsUnconfiguredOrigin() throws Exception {
        mockMvc.perform(options("/auth/login")
                        .header(HttpHeaders.ORIGIN, "https://evil.example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void authHealthRemainsPublicAndDebugSessionEndpointIsRemoved() throws Exception {
        mockMvc.perform(get("/auth/health"))
                .andExpect(status().isOk())
                .andExpect(content().string("Server is running"));

        mockMvc.perform(get("/auth/session"))
                .andExpect(status().isNotFound());
    }

    @Test
    void malformedJwtIsTreatedAsUnauthenticatedInsteadOfCrashing() throws Exception {
        when(jwtService.extractUserName("not-a-valid-jwt"))
                .thenThrow(new MalformedJwtException("Malformed JWT"));

        // Protected endpoint responds with clean 401 JSON
        mockMvc.perform(get("/account/security/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-valid-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // Public health endpoint still succeeds even with stale/invalid header
        mockMvc.perform(get("/auth/health")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-valid-jwt"))
                .andExpect(status().isOk())
                .andExpect(content().string("Server is running"));
    }

    @Test
    void unexpectedServerErrorInJwtFilterIsNotSwallowedAsUnauthenticated() {
        when(jwtService.extractUserName("valid-looking-token")).thenReturn("alice_01");
        when(customUserDetailsService.loadUserByUsername("alice_01"))
                .thenThrow(new IllegalStateException("Database unavailable"));

        assertThrows(IllegalStateException.class, () ->
                mockMvc.perform(get("/account/security/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer valid-looking-token")));
    }
}
