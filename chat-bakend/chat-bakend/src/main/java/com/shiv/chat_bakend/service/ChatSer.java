package com.shiv.chat_bakend.service;
import com.shiv.chat_bakend.dto.ack.SentAckResDto;
import com.shiv.chat_bakend.dto.message.MessageReqDto;
import com.shiv.chat_bakend.dto.message.MessageResDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import com.shiv.chat_bakend.event.MessageSentEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.beans.factory.annotation.Autowired;

@Service
public class ChatSer {
    @Autowired
    private MessageSer messageSer;
    @Autowired
    private OnlinePresenceSer onlinePresenceSer;
    @Autowired
    private CurrentUserSer currentUserSer;
    @Autowired
    private ApplicationEventPublisher eventPublisher;
    @Autowired
    private UserBlockSer userBlockSer;

    public MessageResDto handleMessage(MessageReqDto messageReqDto, String currUserId){
        boolean isBlocked=!userBlockSer.canUserCommunicate(currUserId, messageReqDto.getReceiver());
        MessageResDto messageResDto=messageSer.sendMessage(messageReqDto,currUserId,isBlocked);

        SentAckResDto sentAckResDto=SentAckResDto.builder()
                .messageId(messageResDto.getMessageId())
                .conversationId(messageResDto.getConversationId())
                .messageStatus(messageResDto.getStatus())
                .messageTempId(messageReqDto.getTempMessageId())
                .build();

        eventPublisher.publishEvent(MessageSentEvent.builder()
                .messageResDto(messageResDto)
                .sentAckResDto(sentAckResDto)
                .senderId(currUserId)
                .receiverId(messageReqDto.getReceiver())
                .isBlocked(isBlocked)
                .build());
        return messageResDto;
    }
}
