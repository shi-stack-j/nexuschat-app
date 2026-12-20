package com.shiv.chat_bakend.event;

import com.shiv.chat_bakend.dto.ack.SentAckResDto;
import com.shiv.chat_bakend.dto.message.MessageResDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MessageSentEvent {
    private MessageResDto messageResDto;
    private SentAckResDto sentAckResDto;
    private String senderId;
    private String receiverId;
    private boolean isBlocked;
}
