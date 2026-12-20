package com.shiv.chat_bakend.dto.auth;

import java.time.Instant;

public record RegisterInitResDto(
        String status,
        String enrollmentToken,
        String manualSetupKey,
        String qrCodeDataUri,
        String issuer,
        String accountLabel,
        Instant expiresAt,
        String message
) {}
