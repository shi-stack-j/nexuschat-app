package com.shiv.chat_bakend.dto.conversation;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * Scalar projection for batched conversation clear timestamps.
 */
@Getter
@AllArgsConstructor
public class ConversationClearInfoDto {
    private final Long conversationId;
    private final LocalDateTime clearedAt;
}
