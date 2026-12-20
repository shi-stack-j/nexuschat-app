package com.shiv.chat_bakend.event;

import com.shiv.chat_bakend.dto.ack.ReadAckReqDto;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class MessageReadEvent {
    private final ReadAckReqDto readAckReqDto;
    private final String senderId;
    private final String receiverId;
}
