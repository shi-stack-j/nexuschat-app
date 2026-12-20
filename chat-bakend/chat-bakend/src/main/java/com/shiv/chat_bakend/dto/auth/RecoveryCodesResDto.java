package com.shiv.chat_bakend.dto.auth;

import java.util.List;

public record RecoveryCodesResDto(
        String message,
        List<String> recoveryCodes
) {}
