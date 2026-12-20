package com.shiv.chat_bakend.event;

import com.shiv.chat_bakend.dto.message.MessageEditReqDto;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@AllArgsConstructor
public class MessageEditedEvent {
    private final MessageEditReqDto editReqDto;
    private final String receiverId;
    private final Long conversationId;
    private final LocalDateTime editTime;
}
