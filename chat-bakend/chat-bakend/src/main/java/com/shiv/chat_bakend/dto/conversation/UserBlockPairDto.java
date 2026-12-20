package com.shiv.chat_bakend.dto.conversation;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Scalar projection representing a single block relationship between two users.
 */
@Getter
@AllArgsConstructor
public class UserBlockPairDto {
    private final String blockerId;
    private final String blockedId;
}
