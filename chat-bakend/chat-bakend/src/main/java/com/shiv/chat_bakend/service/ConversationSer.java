package com.shiv.chat_bakend.service;

import com.shiv.chat_bakend.dto.conversation.ConversationClearInfoDto;
import com.shiv.chat_bakend.dto.conversation.ConversationDto;
import com.shiv.chat_bakend.dto.conversation.ConversationReqDto;
import com.shiv.chat_bakend.dto.conversation.ConversationSummaryResDto;
import com.shiv.chat_bakend.dto.conversation.ConversationUnreadCountDto;
import com.shiv.chat_bakend.dto.conversation.DeletedMessageRefDto;
import com.shiv.chat_bakend.dto.conversation.UserBlockPairDto;
import com.shiv.chat_bakend.dto.message.MessageHistoryRowDto;
import com.shiv.chat_bakend.dto.user.UserResDto;
import com.shiv.chat_bakend.mapper.ConversationMapper;
import com.shiv.chat_bakend.mapper.UserMapper;
import com.shiv.chat_bakend.model.ConversationEn;
import com.shiv.chat_bakend.model.UserEn;
import com.shiv.chat_bakend.repository.ConversationRepo;
import com.shiv.chat_bakend.repository.ConversationVisibilityRepo;
import com.shiv.chat_bakend.repository.MessageDeliveryRepo;
import com.shiv.chat_bakend.repository.MessageRepo;
import com.shiv.chat_bakend.repository.MessageVisibilityRepo;
import com.shiv.chat_bakend.repository.OnlinePresenceRepo;
import com.shiv.chat_bakend.repository.UserBlockRepo;
import com.shiv.chat_bakend.repository.UserRep;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ConversationSer {
    @Autowired
    private UserBlockSer userBlockSer;
    @Autowired
    private ConversationVisibilityRepo conversationVisibilityRepo;
    @Autowired
    private ConversationRepo conversationRepo;
    @Autowired
    private UserRep userRep;
    @Autowired
    private MessageRepo messageRepo;
    @Autowired
    private MessageDeliveryRepo messageDeliveryRepo;
    @Autowired
    private OnlinePresenceRepo onlinePresenceRepo;
    @Autowired
    private OnlinePresenceSer onlinePresenceSer;
    @Autowired
    private CurrentUserSer currentUserSer;
    @Autowired
    private MessageVisibilityRepo messageVisibilityRepo;
    @Autowired
    private UserBlockRepo userBlockRepo;

    @Transactional(readOnly = true)
    public ResponseEntity<?> getUserConversations(Pageable pageable) {
        String userId = currentUserSer.getUserId();
        if (userId == null || userId.isBlank()) return ResponseEntity.badRequest().body("UserId is not correct");
        Page<ConversationEn> conversationEns = conversationRepo.findUserConversations(userId, pageable);
        return ResponseEntity.ok(conversationEns);
    }

    /**
     * Batched conversation summary loader eliminating N+1 queries on users, clear timestamps,
     * deleted message IDs, block relationships, unread counts (for unmodified conversations),
     * and wasted COUNT(*) queries for last message lookup.
     */
    @Transactional(readOnly = true)
    public ResponseEntity<?> getConversationSummary(Pageable pageable) {
        String userId = currentUserSer.getUserId();
        if (userId == null || userId.isBlank()) return ResponseEntity.badRequest().body("UserId is not valid");
        Page<ConversationEn> conversationEns = conversationRepo.findUserConversations(userId, pageable);
        List<ConversationEn> conversations = conversationEns.getContent();
        if (conversations.isEmpty()) {
            return ResponseEntity.ok(new PageImpl<>(List.of(), pageable, conversationEns.getTotalElements()));
        }

        Set<Long> conversationIds = conversations.stream()
                .map(ConversationEn::getId)
                .collect(Collectors.toSet());

        Set<String> otherUserIds = conversations.stream()
                .map(c -> getOtherUser(c, userId).getUserId())
                .collect(Collectors.toSet());

        Map<Long, LocalDateTime> clearedAtByConv = conversationVisibilityRepo
                .findClearConversations(conversationIds, userId).stream()
                .collect(Collectors.toMap(
                        ConversationClearInfoDto::getConversationId,
                        ConversationClearInfoDto::getClearedAt,
                        (a, b) -> a.isAfter(b) ? a : b
                ));

        Map<Long, Set<Long>> deletedIdsByConv = new HashMap<>();
        List<DeletedMessageRefDto> deletedRefs =
                messageVisibilityRepo.findDeletedMessageRefsForConversations(userId, conversationIds);
        for (DeletedMessageRefDto ref : deletedRefs) {
            LocalDateTime clearedAt = clearedAtByConv.get(ref.getConversationId());
            if (clearedAt == null || (ref.getDeletedAt() != null && ref.getDeletedAt().isAfter(clearedAt))) {
                deletedIdsByConv.computeIfAbsent(ref.getConversationId(), id -> new HashSet<>()).add(ref.getMessageId());
            }
        }

        Set<Long> simpleConvIds = conversationIds.stream()
                .filter(id -> !clearedAtByConv.containsKey(id) && deletedIdsByConv.getOrDefault(id, Set.of()).isEmpty())
                .collect(Collectors.toSet());

        Map<Long, Long> batchedUnreadCounts = simpleConvIds.isEmpty()
                ? Map.of()
                : messageDeliveryRepo.countUnreadMessagesByConversations(userId, simpleConvIds).stream()
                        .collect(Collectors.toMap(
                                ConversationUnreadCountDto::getConversationId,
                                ConversationUnreadCountDto::getUnreadCount,
                                Long::sum
                        ));

        Set<String> anyBlockUsers = new HashSet<>();
        Set<String> blockedByCurrentUser = new HashSet<>();
        if (!otherUserIds.isEmpty()) {
            List<UserBlockPairDto> blockPairs = userBlockRepo.findBlockPairsForUser(userId, otherUserIds);
            for (UserBlockPairDto pair : blockPairs) {
                if (userId.equals(pair.getBlockerId())) {
                    anyBlockUsers.add(pair.getBlockedId());
                    blockedByCurrentUser.add(pair.getBlockedId());
                } else {
                    anyBlockUsers.add(pair.getBlockerId());
                }
            }
        }

        Pageable singleMessageLimit = PageRequest.of(0, 1);
        List<ConversationSummaryResDto> summaries = conversations.stream()
                .map(conv -> buildSummary(
                        conv,
                        userId,
                        clearedAtByConv.get(conv.getId()),
                        deletedIdsByConv.getOrDefault(conv.getId(), Set.of()),
                        simpleConvIds.contains(conv.getId()) ? batchedUnreadCounts.getOrDefault(conv.getId(), 0L) : null,
                        anyBlockUsers,
                        blockedByCurrentUser,
                        singleMessageLimit
                ))
                .toList();

        return ResponseEntity.ok(new PageImpl<>(summaries, pageable, conversationEns.getTotalElements()));
    }

    private ConversationSummaryResDto buildSummary(
            ConversationEn conversationEn,
            String userId,
            LocalDateTime clearedAt,
            Set<Long> deletedMessageIds,
            Long precomputedUnreadCount,
            Set<String> anyBlockUsers,
            Set<String> blockedByCurrentUser,
            Pageable singleMessageLimit
    ) {
        Long convId = conversationEn.getId();
        long unreadMessages;
        List<MessageHistoryRowDto> latestRows;

        if (deletedMessageIds.isEmpty()) {
            unreadMessages = precomputedUnreadCount != null
                    ? precomputedUnreadCount
                    : messageDeliveryRepo.countUnreadMessagesByConversation(userId, convId, clearedAt);
            latestRows = messageRepo.findLatestMessageForConversation(convId, clearedAt, userId, singleMessageLimit);
        } else {
            unreadMessages = messageDeliveryRepo.countUnreadMessagesByConversationWithDeletedMessages(
                    userId, convId, clearedAt, deletedMessageIds
            );
            latestRows = messageRepo.findLatestMessageForConversationWithDeleted(
                    convId, clearedAt, deletedMessageIds, userId, singleMessageLimit
            );
        }

        String lastMsg = latestRows.isEmpty() ? "" : latestRows.get(0).getContent();
        LocalDateTime lastMessageTime = latestRows.isEmpty() ? null : latestRows.get(0).getSentAt();

        UserEn otherUser = getOtherUser(conversationEn, userId);
        boolean isAnyBlock = anyBlockUsers.contains(otherUser.getUserId());
        boolean isOtherUserBlocked = blockedByCurrentUser.contains(otherUser.getUserId());
        boolean isOtherUserOnline = !isAnyBlock && onlinePresenceSer.isOnline(otherUser.getUserId());

        UserResDto resDto = UserMapper.toUserResDto(otherUser, isOtherUserOnline);
        return ConversationMapper.toConversationResSummary(
                conversationEn, resDto, lastMsg, unreadMessages, lastMessageTime, isOtherUserBlocked
        );
    }

    private UserEn getOtherUser(ConversationEn conversationEn, String currentUserId) {
        return conversationEn.getUserOne().getUserId().equals(currentUserId)
                ? conversationEn.getUserTwo()
                : conversationEn.getUserOne();
    }

    @Transactional
    public ResponseEntity<?> getOrCreateConversation(ConversationReqDto conversationReqDto) {
        String senderId = currentUserSer.getUserId();
        if (senderId == null || senderId.isBlank()) throw new RuntimeException("Sender id is not correct");
        if (conversationReqDto == null) throw new RuntimeException("Conversation request is not valid");
        String userOne, userTwo;
        if (senderId.compareTo(conversationReqDto.getReceiverId()) < 0) {
            userOne = senderId;
            userTwo = conversationReqDto.getReceiverId();
        } else {
            userOne = conversationReqDto.getReceiverId();
            userTwo = senderId;
        }
        if (!userBlockSer.canUserCommunicate(senderId, conversationReqDto.getReceiverId())) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body("User not found.");
        }
        Optional<ConversationEn> conversationEn = conversationRepo.findByUserOne_UserIdAndUserTwo_UserId(userOne, userTwo);
        if (conversationEn.isPresent()) {
            ConversationDto conversationDto = ConversationMapper.toConversationDto(conversationEn.get());
            return ResponseEntity.ok(conversationDto);
        }
        conversationEn = createConversation(userOne, userTwo);
        if (conversationEn.isEmpty()) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error while creating the conversation");
        }
        return ResponseEntity.ok(ConversationMapper.toConversationDto(conversationEn.get()));
    }

    private Optional<ConversationEn> createConversation(String userOne, String userTwo) {
        if (userOne == null || userOne.isBlank() || userTwo == null || userTwo.isBlank()) {
            throw new RuntimeException("User id's are not valid");
        }
        Optional<UserEn> firstUser = userRep.findByUserIdAndIsActiveTrueAndDeletedFalse(userOne);
        if (firstUser.isEmpty()) throw new RuntimeException("UserId :- { " + userOne + " } is not valid");
        Optional<UserEn> secondUser = userRep.findByUserIdAndIsActiveTrueAndDeletedFalse(userTwo);
        if (secondUser.isEmpty()) throw new RuntimeException("UserId :- { " + userTwo + " } is not valid");
        ConversationEn conversationEn = ConversationMapper.toConversationEntity(firstUser.get(), secondUser.get());
        ConversationEn save = conversationRepo.save(conversationEn);
        return Optional.of(save);
    }
}
