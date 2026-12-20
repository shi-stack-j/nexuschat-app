package com.shiv.chat_bakend.service;

import com.shiv.chat_bakend.dto.message.CursorPageResDto;
import com.shiv.chat_bakend.dto.message.MessageDeliveryStatusDto;
import com.shiv.chat_bakend.dto.message.MessageEditReqDto;
import com.shiv.chat_bakend.dto.message.MessageHistoryRowDto;
import com.shiv.chat_bakend.dto.message.MessageReadReqDto;
import com.shiv.chat_bakend.dto.message.MessageReqDto;
import com.shiv.chat_bakend.dto.message.MessageResDto;
import com.shiv.chat_bakend.dto.reaction.MessageReactionDto;
import com.shiv.chat_bakend.enums.MessageStatusEnum;
import com.shiv.chat_bakend.event.MessageDeletedEvent;
import com.shiv.chat_bakend.event.MessageEditedEvent;
import com.shiv.chat_bakend.mapper.MessageMapper;
import com.shiv.chat_bakend.model.ConversationEn;
import com.shiv.chat_bakend.model.ConversationVisibilityEn;
import com.shiv.chat_bakend.model.MessageEn;
import com.shiv.chat_bakend.model.UserEn;
import com.shiv.chat_bakend.projection.MessageReactionProjection;
import com.shiv.chat_bakend.repository.ConversationRepo;
import com.shiv.chat_bakend.repository.ConversationVisibilityRepo;
import com.shiv.chat_bakend.repository.MessageDeliveryRepo;
import com.shiv.chat_bakend.repository.MessageReactionRepo;
import com.shiv.chat_bakend.repository.MessageRepo;
import com.shiv.chat_bakend.repository.MessageVisibilityRepo;
import com.shiv.chat_bakend.repository.UserRep;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Slf4j
public class MessageSer {
    public static final int DEFAULT_PAGE_SIZE = 50;
    public static final int MAX_PAGE_SIZE = 100;

    @Autowired
    private MessageRepo messageRepo;
    @Autowired
    private ConversationRepo conversationRepo;
    @Autowired
    private UserRep userRep;
    @Autowired
    private MessageDeliverySer deliverySer;
    @Autowired
    private CurrentUserSer currentUserSer;
    @Autowired
    private ConversationVisibilityRepo conversationVisibilityRepo;
    @Autowired
    private MessageVisibilityRepo messageVisibilityRepo;
    @Autowired
    private ApplicationEventPublisher eventPublisher;
    @Autowired
    private UserBlockSer userBlockSer;
    @Autowired
    private MessageDeliveryRepo messageDeliveryRepo;
    @Autowired
    private MessageReactionRepo messageReactionRepo;

    /**
     * Fetches conversation message history.
     * Uses genuine cursor-based pagination (sentAt DESC, id DESC; LIMIT size+1; no OFFSET, no COUNT(*))
     * for initial loads (page 0) and any request carrying a cursor pair.
     * Falls back to deterministic OFFSET pagination only when legacy callers explicitly request page > 0 without a cursor.
     */
    @Transactional(readOnly = true)
    public ResponseEntity<?> getLatestConversationMessages(MessageReadReqDto reqDto, Pageable pageable) {
        if (reqDto == null || reqDto.getConversationId() == null || reqDto.getConversationId() <= 0) {
            return ResponseEntity.badRequest().body("Conversation Id is not valid");
        }
        boolean hasBeforeSentAt = reqDto.getBeforeSentAt() != null;
        boolean hasBeforeId = reqDto.getBeforeId() != null;
        if (hasBeforeSentAt != hasBeforeId) {
            return ResponseEntity.badRequest().body("Both beforeSentAt and beforeId must be provided together");
        }

        int requestedSize = reqDto.getSize() != null
                ? reqDto.getSize()
                : (pageable != null && pageable.getPageSize() > 0 ? pageable.getPageSize() : DEFAULT_PAGE_SIZE);
        int effectiveSize = Math.min(Math.max(requestedSize, 1), MAX_PAGE_SIZE);

        boolean useCursor = hasBeforeSentAt || pageable == null || pageable.getPageNumber() == 0;
        if (useCursor) {
            return getConversationMessagesByCursor(
                    reqDto.getConversationId(),
                    reqDto.getBeforeSentAt(),
                    reqDto.getBeforeId(),
                    effectiveSize
            );
        }

        return getConversationMessagesLegacyPage(reqDto.getConversationId(), pageable);
    }

    /**
     * Genuine cursor-based message history retrieval with deterministic (sentAt DESC, id DESC) ordering.
     * Fetches {@code pageSize + 1} rows to compute {@code hasMore} accurately without issuing a COUNT(*) query.
     */
    @Transactional(readOnly = true)
    public ResponseEntity<?> getConversationMessagesByCursor(
            Long conversationId,
            LocalDateTime beforeSentAt,
            Long beforeId,
            Integer requestedSize
    ) {
        if (conversationId == null || conversationId <= 0) {
            return ResponseEntity.badRequest().body("Conversation Id is not valid");
        }
        if ((beforeSentAt != null) != (beforeId != null)) {
            return ResponseEntity.badRequest().body("Both beforeSentAt and beforeId must be provided together");
        }
        if (beforeId != null && beforeId <= 0) {
            return ResponseEntity.badRequest().body("Cursor message id must be greater than 0");
        }

        String userId = currentUserSer.getUserId();
        if (userId == null || userId.isBlank()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("User is not authenticated");
        }
        if (!conversationRepo.existsConversationForUser(conversationId, userId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Conversation not found or not authorized");
        }

        int effectiveSize = requestedSize == null
                ? DEFAULT_PAGE_SIZE
                : Math.min(Math.max(requestedSize, 1), MAX_PAGE_SIZE);

        log.debug("Fetching cursor page for conversationId={}, beforeSentAt={}, beforeId={}, size={}",
                conversationId, beforeSentAt, beforeId, effectiveSize);

        Optional<ConversationVisibilityEn> conversationVisibilityEn =
                conversationVisibilityRepo.findClearConversation(conversationId, userId);
        LocalDateTime clearedAt = conversationVisibilityEn.map(ConversationVisibilityEn::getClearedAt).orElse(null);
        Set<Long> deletedMessageIds = messageVisibilityRepo.findDeletedMessageIds(userId, conversationId, clearedAt);

        Pageable fetchLimit = PageRequest.of(0, effectiveSize + 1);
        List<MessageHistoryRowDto> rows = deletedMessageIds.isEmpty()
                ? messageRepo.findMessagesByCursor(conversationId, clearedAt, userId, beforeSentAt, beforeId, fetchLimit)
                : messageRepo.findMessagesByCursorWithDeleted(conversationId, clearedAt, deletedMessageIds, userId, beforeSentAt, beforeId, fetchLimit);

        boolean hasMore = rows.size() > effectiveSize;
        List<MessageHistoryRowDto> pageRows = hasMore ? rows.subList(0, effectiveSize) : rows;

        List<MessageResDto> content = enrichMessageRows(pageRows, userId);

        LocalDateTime nextBeforeSentAt = null;
        Long nextBeforeId = null;
        if (hasMore && !pageRows.isEmpty()) {
            MessageHistoryRowDto oldest = pageRows.get(pageRows.size() - 1);
            nextBeforeSentAt = oldest.getSentAt();
            nextBeforeId = oldest.getId();
        }

        CursorPageResDto<MessageResDto> response = CursorPageResDto.<MessageResDto>builder()
                .content(content)
                .size(effectiveSize)
                .hasMore(hasMore)
                .nextBeforeSentAt(nextBeforeSentAt)
                .nextBeforeId(nextBeforeId)
                .last(!hasMore)
                .numberOfElements(content.size())
                .empty(content.isEmpty())
                .build();

        return ResponseEntity.ok(response);
    }

    private ResponseEntity<?> getConversationMessagesLegacyPage(Long conversationId, Pageable pageable) {
        String userId = currentUserSer.getUserId();
        if (userId == null || userId.isBlank()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("User is not authenticated");
        }
        if (!conversationRepo.existsConversationForUser(conversationId, userId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Conversation not found or not authorized");
        }

        Optional<ConversationVisibilityEn> conversationVisibilityEn =
                conversationVisibilityRepo.findClearConversation(conversationId, userId);
        LocalDateTime clearedAt = conversationVisibilityEn.map(ConversationVisibilityEn::getClearedAt).orElse(null);
        Set<Long> deletedMessageIds = messageVisibilityRepo.findDeletedMessageIds(userId, conversationId, clearedAt);

        Pageable unsortedSafePage = PageRequest.of(
                pageable.getPageNumber(),
                Math.min(Math.max(pageable.getPageSize(), 1), MAX_PAGE_SIZE)
        );
        Page<MessageEn> messageEns = deletedMessageIds.isEmpty()
                ? messageRepo.findMessagesOfConversation(conversationId, clearedAt, userId, unsortedSafePage)
                : messageRepo.findMessagesOfConversationWithDeleted(conversationId, clearedAt, deletedMessageIds, userId, unsortedSafePage);

        List<MessageHistoryRowDto> rows = messageEns.getContent().stream()
                .map(msg -> new MessageHistoryRowDto(
                        msg.getId(),
                        msg.getConversation().getId(),
                        msg.getContent(),
                        msg.getSender().getUserId(),
                        msg.isDeletedForEveryOne(),
                        msg.isEdited(),
                        msg.getEditedAt(),
                        msg.getSentAt()
                ))
                .toList();

        List<MessageResDto> enriched = enrichMessageRows(rows, userId);
        Map<Long, MessageResDto> byId = enriched.stream()
                .collect(Collectors.toMap(MessageResDto::getMessageId, dto -> dto, (a, b) -> a));

        Page<MessageResDto> messages = messageEns.map(msg -> byId.get(msg.getId()));
        return ResponseEntity.ok(messages);
    }

    private List<MessageResDto> enrichMessageRows(List<MessageHistoryRowDto> pageRows, String userId) {
        if (pageRows.isEmpty()) {
            return List.of();
        }

        Set<Long> outgoingMessageIds = pageRows.stream()
                .filter(row -> userId.equals(row.getSenderId()))
                .map(MessageHistoryRowDto::getId)
                .collect(Collectors.toSet());

        Map<Long, MessageStatusEnum> messageStatusMap = outgoingMessageIds.isEmpty()
                ? Map.of()
                : messageDeliveryRepo.findStatusesByMessageIds(outgoingMessageIds).stream()
                        .collect(Collectors.toMap(
                                MessageDeliveryStatusDto::getMessageId,
                                MessageDeliveryStatusDto::getStatus,
                                MessageSer::preferHigherStatus
                        ));

        List<Long> messageIds = pageRows.stream()
                .map(MessageHistoryRowDto::getId)
                .toList();

        Map<Long, List<MessageReactionDto>> reactionsMap = messageReactionRepo.findReactionsByMessageIds(messageIds)
                .stream()
                .collect(Collectors.groupingBy(
                        MessageReactionProjection::getMessageId,
                        Collectors.mapping(
                                reaction -> new MessageReactionDto(reaction.getUserId(), reaction.getEmoji()),
                                Collectors.toList()
                        )
                ));

        return pageRows.stream()
                .map(row -> MessageMapper.toMessageResDto(
                        row,
                        messageStatusMap.get(row.getId()),
                        reactionsMap.getOrDefault(row.getId(), List.of())
                ))
                .toList();
    }

    private static MessageStatusEnum preferHigherStatus(MessageStatusEnum a, MessageStatusEnum b) {
        if (a == MessageStatusEnum.BLOCKED || b == MessageStatusEnum.BLOCKED) {
            return MessageStatusEnum.BLOCKED;
        }
        if (a == MessageStatusEnum.READ || b == MessageStatusEnum.READ) {
            return MessageStatusEnum.READ;
        }
        if (a == MessageStatusEnum.DELIVERED || b == MessageStatusEnum.DELIVERED) {
            return MessageStatusEnum.DELIVERED;
        }
        return a != null ? a : b;
    }

    // This method is used to manage the message flow
    @Transactional
    public MessageResDto sendMessage(MessageReqDto messageReqDto, String senderId, boolean isBlocked) {
        log.debug("Sending message from senderId={}", senderId);
        if (messageReqDto == null || senderId == null || senderId.isBlank()) {
            throw new RuntimeException("Message Request is not valid");
        }
        Optional<UserEn> sender = userRep.findByUserIdAndIsActiveTrueAndDeletedFalse(senderId);
        if (sender.isEmpty()) throw new RuntimeException("Sender is not valid");
        Optional<UserEn> receiver = userRep.findByUserIdAndIsActiveTrueAndDeletedFalse(messageReqDto.getReceiver());
        if (receiver.isEmpty()) throw new RuntimeException("Receiver not found");
        String firstUser;
        String secondUser;
        if (sender.get().getUserId().compareTo(receiver.get().getUserId()) < 0) {
            secondUser = receiver.get().getUserId();
            firstUser = sender.get().getUserId();
        } else {
            secondUser = sender.get().getUserId();
            firstUser = receiver.get().getUserId();
        }
        ConversationEn conversationEn = conversationRepo.findByUserOne_UserIdAndUserTwo_UserId(firstUser, secondUser).orElseThrow();
        MessageEn messageEn = MessageMapper.toMessageEn(messageReqDto, sender.get(), receiver.get(), conversationEn);
        MessageEn savedMessageEn = messageRepo.save(messageEn);
        if (!isBlocked) {
            conversationEn.setLastMessageAt(savedMessageEn.getSentAt());
            conversationRepo.save(conversationEn);
        }
        deliverySer.createDelivery(savedMessageEn, isBlocked);
        return MessageMapper.toMessageResDto(
                savedMessageEn,
                isBlocked ? MessageStatusEnum.BLOCKED : MessageStatusEnum.SENT,
                List.of()
        );
    }

    @Transactional
    public ResponseEntity<?> editMessage(MessageEditReqDto editReqDto) {
        if (editReqDto == null) return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Edit request is not valid");
        String userId = currentUserSer.getUserId();
        MessageEn messageEn = messageRepo.findAuthorizedMessageForSender(userId, editReqDto.getMessageId())
                .orElseThrow(() -> new AccessDeniedException("Message not found or you are not authorized to edit it."));
        Long conversationId = messageEn.getConversation().getId();
        String receiverID = messageEn.getReceiver().getUserId();
        boolean isDeleted = isDeletedFromBothSide(messageEn);
        if (isDeleted) return ResponseEntity.badRequest().body("Message already deleted");
        boolean isEditable = isEditable(messageEn);
        if (!isEditable) return ResponseEntity.badRequest().body("Message edit window expired");
        boolean isAlreadyDeleted = checkDeleteFromMySide(messageEn, conversationId, userId);
        if (isAlreadyDeleted) return ResponseEntity.badRequest().body("Message already deleted");
        if (messageEn.getOriginalContent() == null || messageEn.getOriginalContent().isEmpty()) {
            messageEn.setOriginalContent(messageEn.getContent());
        }
        LocalDateTime editTime = LocalDateTime.now();
        messageEn.setEditedAt(editTime);
        messageEn.setContent(editReqDto.getNewContent());
        messageEn.setEdited(true);
        eventPublisher.publishEvent(new MessageEditedEvent(editReqDto, receiverID, conversationId, editTime));
        return ResponseEntity.ok("Message Updated Successfully");
    }

    // Delete from everyone
    @Transactional
    public ResponseEntity<?> deleteFromEveryOne(Long messageId) {
        if (messageId == null || messageId <= 0) return ResponseEntity.badRequest().body("Message id is not correct");
        String currUser = currentUserSer.getUserId();
        Optional<MessageEn> messageEn = messageRepo.findAuthorizedMessageForSender(currUser, messageId);
        if (messageEn.isEmpty()) {
            throw new AccessDeniedException("Message not found or you are not authorized to delete it.");
        }
        boolean isDeleted = isDeletedFromBothSide(messageEn.get());
        String receiverId = messageEn.get().getReceiver().getUserId();
        Long conversationId = messageEn.get().getConversation().getId();
        if (isDeleted) return ResponseEntity.badRequest().body("Message already deleted...");
        boolean isEditable = isEditable(messageEn.get());
        if (!isEditable) return ResponseEntity.ok().body("Message cannot be deleted");
        LocalDateTime deleteTime = LocalDateTime.now();
        messageEn.get().setDeletedAt(deleteTime);
        messageEn.get().setDeletedForEveryOne(true);
        messageEn.get().setOriginalContent(messageEn.get().getContent());
        messageEn.get().setContent("This message was deleted.");
        eventPublisher.publishEvent(new MessageDeletedEvent(messageId, receiverId, conversationId, deleteTime));
        return ResponseEntity.ok("Message Deleted Successfully");
    }

    private boolean isDeletedFromBothSide(MessageEn messageEn) {
        return messageEn.isDeletedForEveryOne();
    }

    private boolean isEditable(MessageEn messageEn) {
        return Duration.between(messageEn.getSentAt(), LocalDateTime.now()).toMinutes() <= 30;
    }

    private boolean checkDeleteFromMySide(MessageEn messageEn, Long conversationId, String userId) {
        boolean isAlreadyDeleted = messageVisibilityRepo.checkIsDeleted(userId, messageEn.getId());
        if (isAlreadyDeleted) return true;
        return conversationVisibilityRepo.checkIsMessageCleared(conversationId, userId, messageEn.getSentAt()).orElse(false);
    }
}
