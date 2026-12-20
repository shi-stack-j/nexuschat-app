package com.shiv.chat_bakend.dto.message;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * Scalar JPQL projection for message history rows to avoid entity hydration and N+1 lazy loads.
 */
@Getter
@AllArgsConstructor
public class MessageHistoryRowDto {
    private final Long id;
    private final Long conversationId;
    private final String content;
    private final String senderId;
    private final boolean deletedForEveryOne;
    private final boolean edited;
    private final LocalDateTime editedAt;
    private final LocalDateTime sentAt;
}
