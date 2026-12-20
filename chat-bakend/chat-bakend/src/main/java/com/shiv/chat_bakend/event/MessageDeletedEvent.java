package com.shiv.chat_bakend.event;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@AllArgsConstructor
public class MessageDeletedEvent {
    private final Long messageId;
    private final String receiverId;
    private final Long conversationId;
    private final LocalDateTime deleteTime;
}
