package com.shiv.chat_bakend.event;

import com.shiv.chat_bakend.dto.ack.DeliveryAckReqDto;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class MessageDeliveredEvent {
    private final DeliveryAckReqDto deliveryAckReqDto;
    private final String senderId;
    private final String receiverId;
    private final Long conversationId;
}
