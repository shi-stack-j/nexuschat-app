package com.shiv.chat_bakend.security;

import com.shiv.chat_bakend.model.UserEn;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class JwtTokenVersionTest {

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService();
        byte[] key = new byte[32];
        for (int i = 0; i < key.length; i++) key[i] = (byte) (i + 3);
        ReflectionTestUtils.setField(jwtService, "secret", Base64.getEncoder().encodeToString(key));
        ReflectionTestUtils.setField(jwtService, "expirationTime", Duration.ofMinutes(20));
    }

    @Test
    void accessTokenValidatedAndInvalidatedWhenTokenVersionChanges() {
        UserEn user = new UserEn();
        user.setUserId("alice_01");
        user.setNickName("Alice");
        user.setActive(true);
        user.setTokenVersion(0L);
        CustomUserDetails detailsV0 = new CustomUserDetails(user);

        String accessToken = jwtService.generateToken(detailsV0);
        assertTrue(jwtService.validateToken(accessToken, detailsV0));

        // After password change/reset, tokenVersion increments to 1 → old token is rejected
        user.setTokenVersion(1L);
        CustomUserDetails detailsV1 = new CustomUserDetails(user);
        assertFalse(jwtService.validateToken(accessToken, detailsV1));

        // Enrollment token is NEVER accepted as a normal session access token
        String enrollmentToken = jwtService.generateEnrollmentToken("alice_01", 30);
        assertFalse(jwtService.validateToken(enrollmentToken, detailsV1));
        assertEquals("alice_01", jwtService.validateEnrollmentTokenAndGetUserId(enrollmentToken));
    }
}
