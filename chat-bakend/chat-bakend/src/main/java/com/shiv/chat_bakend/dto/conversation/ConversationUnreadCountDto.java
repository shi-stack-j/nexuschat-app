package com.shiv.chat_bakend.dto.conversation;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Scalar projection for batched unread counts per conversation.
 */
@Getter
@AllArgsConstructor
public class ConversationUnreadCountDto {
    private final Long conversationId;
    private final long unreadCount;
}
