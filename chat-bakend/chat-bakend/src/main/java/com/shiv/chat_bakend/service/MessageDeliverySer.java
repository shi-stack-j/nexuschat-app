package com.shiv.chat_bakend.service;

import com.shiv.chat_bakend.dto.ack.DeliveryAckReqDto;
import com.shiv.chat_bakend.dto.message.MarkReadReqDto;
import com.shiv.chat_bakend.enums.MessageStatusEnum;
import com.shiv.chat_bakend.event.MessageDeliveredEvent;
import com.shiv.chat_bakend.mapper.MessageDeliveryMapper;
import com.shiv.chat_bakend.model.MessageDeliveryEn;
import com.shiv.chat_bakend.model.MessageEn;
import com.shiv.chat_bakend.model.UserEn;
import com.shiv.chat_bakend.repository.ConversationRepo;
import com.shiv.chat_bakend.repository.MessageDeliveryRepo;
import com.shiv.chat_bakend.repository.UserRep;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Slf4j
public class MessageDeliverySer {
    @Autowired
    private MessageDeliveryRepo messageDeliveryRepo;
    @Autowired
    private UserRep userRep;
    @Autowired
    private ConversationRepo conversationRepo;
    @Autowired
    private CurrentUserSer currentUserSer;
    @Autowired
    private OnlinePresenceSer onlinePresenceSer;
    @Autowired
    private ApplicationEventPublisher eventPublisher;

    // Creates delivery record and publishes post-commit notification event (no WebSocket push inside DB tx)
    @Transactional
    public ResponseEntity<?> createDelivery(MessageEn messageEn, boolean isBlocked) {
        if (messageEn == null) return ResponseEntity.badRequest().body("Message request is not valid");
        UserEn receiver = messageEn.getReceiver();
        if (receiver == null || receiver.isDeleted() || !receiver.isActive()) {
            return ResponseEntity.badRequest().body("Receiver Not found");
        }

        boolean isReceiverOnline = onlinePresenceSer.isOnline(receiver.getUserId());
        MessageStatusEnum status = isBlocked ? MessageStatusEnum.BLOCKED : MessageStatusEnum.SENT;
        MessageDeliveryEn messageDeliveryEn = MessageDeliveryMapper.toMessageDeliveryEn(messageEn, status);
        if (isReceiverOnline) {
            messageDeliveryEn.setDeliveredAt(java.time.LocalDateTime.now());
        }
        messageDeliveryRepo.save(messageDeliveryEn);
        if (isReceiverOnline && !isBlocked) {
            DeliveryAckReqDto ack = new DeliveryAckReqDto();
            ack.setMessageId(messageEn.getId());
            eventPublisher.publishEvent(new MessageDeliveredEvent(
                    ack,
                    messageEn.getSender().getUserId(),
                    receiver.getUserId(),
                    messageEn.getConversation().getId()
            ));
        }
        return ResponseEntity.ok("Message Delivery Created");
    }

    // Marks messages in a conversation as Read
    @Transactional
    public ResponseEntity<?> markAsRead(MarkReadReqDto markReadReqDto) {
        log.debug("Calling markAsRead for conversationId={}", markReadReqDto != null ? markReadReqDto.getConversationId() : null);
        String currUserId = currentUserSer.getUserId();
        if (markReadReqDto == null || currUserId == null || currUserId.isBlank()) {
            return ResponseEntity.badRequest().body("Conversation or userID is not valid");
        }
        boolean isExists = conversationRepo.existsConversationForUser(markReadReqDto.getConversationId(), currUserId);
        if (!isExists) throw new AccessDeniedException("Conversation not found or not authorized.");
        int count = messageDeliveryRepo.markConversationMessagesAsRead(currUserId, markReadReqDto.getConversationId());
        return ResponseEntity.ok("[ " + count + " ] Messages mark as read");
    }

    // Marks pending SENT messages as DELIVERED and emits post-commit notifications
    @Transactional
    public ResponseEntity<?> markAsDelivered(String userId) {
        if (userId == null || userId.isBlank()) {
            return ResponseEntity.badRequest().body("userID is not valid");
        }
        boolean userExists = userRep.existsByUserIdAndDeletedFalseAndIsActiveTrue(userId);
        if (!userExists) return ResponseEntity.badRequest().body("User not found");

        List<Object[]> pending = messageDeliveryRepo.findPendingSendersAndConversations(userId);
        int count = messageDeliveryRepo.markPendingMessagesDelivered(userId);

        if (pending != null && !pending.isEmpty()) {
            for (Object[] item : pending) {
                String senderId = (String) item[0];
                Long conversationId = (Long) item[1];
                eventPublisher.publishEvent(new MessageDeliveredEvent(null, senderId, userId, conversationId));
            }
        }
        return ResponseEntity.ok("[ " + count + " ] Messages mark as Delivered");
    }

    @Transactional(readOnly = true)
    public ResponseEntity<?> getUnreadCountsOfUser() {
        String userId = currentUserSer.getUserId();
        if (userId == null || userId.isBlank()) {
            return ResponseEntity.badRequest().body("userID is not valid");
        }
        boolean userExists = userRep.existsByUserIdAndDeletedFalseAndIsActiveTrue(userId);
        if (!userExists) return ResponseEntity.badRequest().body("User not found");
        Long count = messageDeliveryRepo.countUnreadMessages(userId);
        return ResponseEntity.ok(count);
    }

    @Transactional(readOnly = true)
    public ResponseEntity<?> getUnreadCountsOfConversation(Long conversationId) {
        String userId = currentUserSer.getUserId();
        if (conversationId == null || conversationId <= 0 || userId == null || userId.isBlank()) {
            return ResponseEntity.badRequest().body("Conversation or userID is not valid");
        }
        boolean userExists = userRep.existsByUserIdAndDeletedFalseAndIsActiveTrue(userId);
        if (!userExists) return ResponseEntity.badRequest().body("User not found");
        boolean isParticipant = conversationRepo.existsConversationForUser(conversationId, userId);
        if (!isParticipant) {
            throw new AccessDeniedException("You do not have permission to access this conversation.");
        }
        Long count = messageDeliveryRepo.countUnreadMessagesByConversation(userId, conversationId, null);
        return ResponseEntity.ok(count);
    }
}
