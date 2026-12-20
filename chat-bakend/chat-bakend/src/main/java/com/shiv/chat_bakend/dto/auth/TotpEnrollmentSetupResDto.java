package com.shiv.chat_bakend.dto.auth;

import java.time.Instant;

public record TotpEnrollmentSetupResDto(
        String manualSetupKey,
        String qrCodeDataUri,
        String issuer,
        String accountLabel,
        Instant expiresAt
) {}
