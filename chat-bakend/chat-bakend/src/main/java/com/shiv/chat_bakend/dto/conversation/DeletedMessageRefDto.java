package com.shiv.chat_bakend.dto.conversation;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * Scalar projection for batched per-user deleted message references.
 */
@Getter
@AllArgsConstructor
public class DeletedMessageRefDto {
    private final Long conversationId;
    private final Long messageId;
    private final LocalDateTime deletedAt;
}
