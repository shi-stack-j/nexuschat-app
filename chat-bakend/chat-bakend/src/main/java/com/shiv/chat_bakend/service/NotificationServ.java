package com.shiv.chat_bakend.service;

import com.shiv.chat_bakend.dto.WebSocketEventResDto;
import com.shiv.chat_bakend.dto.ack.DeliveryAckReqDto;
import com.shiv.chat_bakend.dto.ack.ReadAckReqDto;
import com.shiv.chat_bakend.dto.ack.SentAckResDto;
import com.shiv.chat_bakend.dto.ack.TypingAckReqDto;
import com.shiv.chat_bakend.dto.message.MessageEditReqDto;
import com.shiv.chat_bakend.dto.message.MessageNotificationInfoDto;
import com.shiv.chat_bakend.dto.reaction.MessageReactionResponseDto;
import com.shiv.chat_bakend.enums.MessageStatusEnum;
import com.shiv.chat_bakend.enums.WebSocketEventTypeEnum;
import com.shiv.chat_bakend.event.*;
import com.shiv.chat_bakend.evenentPayloads.*;
import com.shiv.chat_bakend.mapper.WebSocketEventMapper;
import com.shiv.chat_bakend.repository.ConversationRepo;
import com.shiv.chat_bakend.repository.MessageDeliveryRepo;
import com.shiv.chat_bakend.repository.UserBlockRepo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;
import java.util.Set;

@Service
@Slf4j
public class NotificationServ {
    @Autowired
    private ConversationRepo conversationRepo;
    @Autowired
    private MessageDeliveryRepo deliveryRepo;
    @Autowired
    private SimpMessagingTemplate simpMessagingTemplate;
    @Autowired
    private UserBlockRepo userBlockRepo;
    @Autowired
    private UserBlockSer userBlockSer;
    @Autowired
    private ConversationSerialExecutor conversationSerialExecutor;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handleMessageSentEvent(MessageSentEvent event) {
        Long conversationId = event.getMessageResDto().getConversationId();
        submitNotificationTask(conversationId, "MessageSentEvent:" + event.getMessageResDto().getMessageId(), () -> {
            log.info("Handling MessageSentEvent after commit for messageId: {}", event.getMessageResDto().getMessageId());
            notifySent(event.getSentAckResDto(), event.getSenderId());

            if (!event.isBlocked()) {
                simpMessagingTemplate.convertAndSendToUser(
                        event.getReceiverId(),
                        "/queue/messages",
                        event.getMessageResDto()
                );
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handleMessageEditedEvent(MessageEditedEvent event) {
        submitNotificationTask(event.getConversationId(), "MessageEditedEvent:" + event.getEditReqDto().getMessageId(), () ->
            notifyMessageEdit(event.getEditReqDto(), event.getReceiverId(), event.getConversationId(), event.getEditTime())
        );
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handleMessageDeletedEvent(MessageDeletedEvent event) {
        submitNotificationTask(event.getConversationId(), "MessageDeletedEvent:" + event.getMessageId(), () ->
            notifyMessageDelete(event.getMessageId(), event.getReceiverId(), event.getConversationId(), event.getDeleteTime())
        );
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handleMessageReadEvent(MessageReadEvent event) {
        Long conversationId = event.getReadAckReqDto().getConversationId();
        submitNotificationTask(conversationId, "MessageReadEvent:" + conversationId, () ->
            notifyReadDirect(conversationId, event.getSenderId(), event.getReceiverId())
        );
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handleMessageDeliveredEvent(MessageDeliveredEvent event) {
        Long messageId = event.getDeliveryAckReqDto() != null ? event.getDeliveryAckReqDto().getMessageId() : null;
        submitNotificationTask(event.getConversationId(), "MessageDeliveredEvent:" + messageId, () ->
            notifyDeliveryDirect(messageId, event.getSenderId(), event.getConversationId())
        );
    }

    private void submitNotificationTask(Long conversationId, String eventLabel, Runnable task) {
        ConversationSerialExecutor.SubmissionResult result = conversationSerialExecutor.trySubmit(conversationId, task);
        if (result != ConversationSerialExecutor.SubmissionResult.SCHEDULED) {
            log.error("CRITICAL: Failed to schedule notification {} for conversationId={}: {}",
                    eventLabel, conversationId, result);
            throw new java.util.concurrent.RejectedExecutionException(
                    "Notification " + eventLabel + " rejected for conversationId=" + conversationId + ": " + result
            );
        }
    }

    public void notifyOnline(String userId){
        Set<String> totalFriends=conversationRepo.findFriendIds(userId);
        if(totalFriends.isEmpty())return;
        Set<String> blockedUsers=userBlockRepo.findBlockedUsers(userId);
        totalFriends.removeAll(blockedUsers);
        UserPresencePayload userPresencePayload=UserPresencePayload.builder().online(true).userId(userId).build();
        for(String friend:totalFriends){
            sendEvent(friend,WebSocketEventTypeEnum.USER_ONLINE,userPresencePayload);
        }
    }

    public void notifyOnline(String blockedUserId,String currentUserId){
        if(blockedUserId==null || blockedUserId.isEmpty() || currentUserId==null || currentUserId.isEmpty()) throw new RuntimeException("Acknowledgement request is not valid");
        UserPresencePayload payload=UserPresencePayload.builder().userId(currentUserId).online(true).build();
        sendEvent(blockedUserId,WebSocketEventTypeEnum.USER_ONLINE,payload);
    }

    public void notifyOffline(String userId){
        if(userId==null || userId.isEmpty())throw new RuntimeException("Offline ack request is not valid");
        Set<String> totalFriends=conversationRepo.findFriendIds(userId);
        if(totalFriends.isEmpty())return;
        Set<String> blockedUsers=userBlockRepo.findBlockedUsers(userId);
        totalFriends.removeAll(blockedUsers);
        UserPresencePayload userPresencePayload=UserPresencePayload.builder().online(false).userId(userId).build();
        for(String friend:totalFriends){
            sendEvent(friend,WebSocketEventTypeEnum.USER_OFFLINE,userPresencePayload);
        }
    }

    public void notifyOffline(String blockedUserId,String currentUserId){
        if(blockedUserId==null || blockedUserId.isEmpty() || currentUserId==null || currentUserId.isEmpty()) throw new RuntimeException("Acknowledgement request is not valid");
        UserPresencePayload payload=UserPresencePayload.builder().userId(currentUserId).online(false).build();
        sendEvent(blockedUserId,WebSocketEventTypeEnum.USER_OFFLINE,payload);
    }

    public void notifyTyping(String senderId, TypingAckReqDto typingAckReqDto){
        if(typingAckReqDto==null || senderId==null || senderId.isEmpty())throw new RuntimeException("typing ack request is not valid");
        String receiverId=conversationRepo.findReceiver(typingAckReqDto.getConversationId(),senderId).orElseThrow(()->new RuntimeException("No conversation found with the given id or not belongs to you"));
        if (!userBlockSer.canUserCommunicate(senderId, receiverId)) {
            return;
        }
        TypingStatusPayload typingStatusPayload=TypingStatusPayload
                .builder()
                .typing(typingAckReqDto.isTyping())
                .conversationId(typingAckReqDto.getConversationId())
                .senderId(senderId)
                .build();
        sendEvent(receiverId,WebSocketEventTypeEnum.USER_TYPING,typingStatusPayload);
    }

    public void notifyDelivery(DeliveryAckReqDto deliveryAckReqDto,String receiverId){
        if(deliveryAckReqDto==null)throw new RuntimeException("Ack request is not valid");
        MessageNotificationInfoDto messageInfo = deliveryRepo.findMessageInfo(deliveryAckReqDto.getMessageId(),receiverId)
                .orElseThrow(() -> new RuntimeException("Invalid message or unauthorized receiver"));
        MessageStatusPayload statusPayload=MessageStatusPayload.builder().messageId(deliveryAckReqDto.getMessageId()).status(MessageStatusEnum.DELIVERED).conversationId(messageInfo.getConversationId()).build();
        sendEvent(messageInfo.getSenderId(),WebSocketEventTypeEnum.USER_MESSAGE,statusPayload);
    }

    public void notifyDeliveryDirect(Long messageId, String senderId, Long conversationId){
        MessageStatusPayload statusPayload=MessageStatusPayload.builder().messageId(messageId).status(MessageStatusEnum.DELIVERED).conversationId(conversationId).build();
        sendEvent(senderId,WebSocketEventTypeEnum.USER_MESSAGE,statusPayload);
    }

    public void notifyRead(ReadAckReqDto readAckReqDto, String receiverId){
        if(readAckReqDto==null || receiverId==null || receiverId.isEmpty())throw new RuntimeException("Ack request is not valid");
        String senderId=conversationRepo.findReceiver(readAckReqDto.getConversationId(),receiverId)
                .orElseThrow(() -> new RuntimeException("Invalid conversation or unauthorized receiver"));
        if(!userBlockSer.canUserCommunicate(receiverId,senderId))return;
        notifyReadDirect(readAckReqDto.getConversationId(), senderId, receiverId);
    }

    public void notifyReadDirect(Long conversationId, String senderId, String receiverId){
        if(!userBlockSer.canUserCommunicate(receiverId,senderId))return;
        MessageStatusPayload statusPayload=MessageStatusPayload.builder().conversationId(conversationId).status(MessageStatusEnum.READ).build();
        sendEvent(senderId,WebSocketEventTypeEnum.USER_MESSAGE,statusPayload);
    }

    public void notifyMessageEdit(MessageEditReqDto editReqDto,String receiverId, Long conversationId, LocalDateTime editTime){
        if(editReqDto==null )throw new RuntimeException("edit req details cannot be null");
        MessageEditPayload messageEditPayload=MessageEditPayload
                .builder()
                .conversationId(conversationId)
                .editedAt(editTime)
                .content(editReqDto.getNewContent())
                .messageId(editReqDto.getMessageId())
                .build();
        sendEvent(receiverId,WebSocketEventTypeEnum.MESSAGE_EDITED,messageEditPayload);
    }

    public void notifyMessageDelete(Long messageId,String receiverId, Long conversationId, LocalDateTime deleteTime){
        MessageDeletePayload messageDeletePayload=MessageDeletePayload
                .builder()
                .content("This message was deleted.")
                .conversationId(conversationId)
                .messageId(messageId)
                .deletedAt(deleteTime)
                .build();
        sendEvent(receiverId,WebSocketEventTypeEnum.MESSAGE_DELETED,messageDeletePayload);
    }

    public void notifySent(SentAckResDto resDto,String currentUser){
        if(resDto==null || currentUser==null || currentUser.isEmpty() )throw new RuntimeException("Ack request is not valid");
        sendEvent(
                currentUser,
                WebSocketEventTypeEnum.USER_MESSAGE,
                resDto
        );
    }

    public void notifyReaction(MessageReactionResponseDto responseDto,String currentUserId){
        if(responseDto==null || currentUserId==null || currentUserId.isEmpty())throw new RuntimeException("reaction ack request is not valid");
        String receiverId=conversationRepo.findReceiver(responseDto.getConversationId(),currentUserId).orElseThrow(()->new RuntimeException("No conversation found with the given id or not belongs to you"));
        if (!userBlockSer.canUserCommunicate(currentUserId, receiverId)) {
            return;
        }
        sendEvent(receiverId,WebSocketEventTypeEnum.MESSAGE_REACTION,responseDto);
    }

    private <T> void sendEvent(
            String toUserId,
            WebSocketEventTypeEnum eventTypeEnum,
            T payload
    ){
        log.debug(
                "Sending {} event to {}",
                eventTypeEnum,
                toUserId
        );

        WebSocketEventResDto<T> webSocketEventResDto=WebSocketEventMapper.webSocketEventResDto(payload,eventTypeEnum);
        simpMessagingTemplate.convertAndSendToUser(
                toUserId,
                "/queue/notifications",
                webSocketEventResDto
        );
    }
}
