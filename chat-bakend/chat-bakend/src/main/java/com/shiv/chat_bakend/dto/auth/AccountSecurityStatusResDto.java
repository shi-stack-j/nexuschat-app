package com.shiv.chat_bakend.dto.auth;

public record AccountSecurityStatusResDto(
        String userId,
        String fullName,
        String email,
        String phoneNumber,
        boolean phoneVerified,
        boolean totpEnabled,
        String accountStatus,
        long remainingRecoveryCodes
) {}
