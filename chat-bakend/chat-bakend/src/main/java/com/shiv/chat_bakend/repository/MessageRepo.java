package com.shiv.chat_bakend.repository;

import com.shiv.chat_bakend.dto.message.MessageHistoryRowDto;
import com.shiv.chat_bakend.model.MessageEn;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface MessageRepo extends JpaRepository<MessageEn, Long> {

    Page<MessageEn> findByConversation_IdOrderBySentAtDescIdDesc(Long conversationId, Pageable pageable);

    /**
     * Genuine cursor-based message history fetch (no OFFSET, no COUNT(*), deterministic sentAt DESC + id DESC order).
     * Uses scalar DTO projection to eliminate entity hydration and N+1 lazy loads on sender/receiver/conversation.
     * Uses NOT EXISTS instead of INNER JOIN on message_delivery to prevent duplicate message rows.
     */
    @Query("""
        SELECT new com.shiv.chat_bakend.dto.message.MessageHistoryRowDto(
            m.id,
            m.conversation.id,
            m.content,
            m.sender.userId,
            m.isDeletedForEveryOne,
            m.isEdited,
            m.editedAt,
            m.sentAt
        )
        FROM MessageEn m
        WHERE m.conversation.id = :conversationId
          AND (:clearedAt IS NULL OR m.sentAt > :clearedAt)
          AND (
              :beforeSentAt IS NULL
              OR m.sentAt < :beforeSentAt
              OR (m.sentAt = :beforeSentAt AND m.id < :beforeId)
          )
          AND (
              m.sender.userId = :userId
              OR NOT EXISTS (
                  SELECT 1
                  FROM MessageDeliveryEn mde
                  WHERE mde.message.id = m.id
                    AND mde.status = com.shiv.chat_bakend.enums.MessageStatusEnum.BLOCKED
              )
          )
        ORDER BY m.sentAt DESC, m.id DESC
    """)
    List<MessageHistoryRowDto> findMessagesByCursor(
            @Param("conversationId") Long conversationId,
            @Param("clearedAt") LocalDateTime clearedAt,
            @Param("userId") String userId,
            @Param("beforeSentAt") LocalDateTime beforeSentAt,
            @Param("beforeId") Long beforeId,
            Pageable pageable
    );

    /**
     * Cursor-based message history fetch excluding per-user deleted message IDs.
     */
    @Query("""
        SELECT new com.shiv.chat_bakend.dto.message.MessageHistoryRowDto(
            m.id,
            m.conversation.id,
            m.content,
            m.sender.userId,
            m.isDeletedForEveryOne,
            m.isEdited,
            m.editedAt,
            m.sentAt
        )
        FROM MessageEn m
        WHERE m.conversation.id = :conversationId
          AND (:clearedAt IS NULL OR m.sentAt > :clearedAt)
          AND m.id NOT IN :deletedMessageIds
          AND (
              :beforeSentAt IS NULL
              OR m.sentAt < :beforeSentAt
              OR (m.sentAt = :beforeSentAt AND m.id < :beforeId)
          )
          AND (
              m.sender.userId = :userId
              OR NOT EXISTS (
                  SELECT 1
                  FROM MessageDeliveryEn mde
                  WHERE mde.message.id = m.id
                    AND mde.status = com.shiv.chat_bakend.enums.MessageStatusEnum.BLOCKED
              )
          )
        ORDER BY m.sentAt DESC, m.id DESC
    """)
    List<MessageHistoryRowDto> findMessagesByCursorWithDeleted(
            @Param("conversationId") Long conversationId,
            @Param("clearedAt") LocalDateTime clearedAt,
            @Param("deletedMessageIds") Set<Long> deletedMessageIds,
            @Param("userId") String userId,
            @Param("beforeSentAt") LocalDateTime beforeSentAt,
            @Param("beforeId") Long beforeId,
            Pageable pageable
    );

    /**
     * Non-COUNT projection for fetching the latest visible message of a conversation summary.
     */
    @Query("""
        SELECT new com.shiv.chat_bakend.dto.message.MessageHistoryRowDto(
            m.id,
            m.conversation.id,
            m.content,
            m.sender.userId,
            m.isDeletedForEveryOne,
            m.isEdited,
            m.editedAt,
            m.sentAt
        )
        FROM MessageEn m
        WHERE m.conversation.id = :conversationId
          AND (:clearedAt IS NULL OR m.sentAt > :clearedAt)
          AND (
              m.sender.userId = :userId
              OR NOT EXISTS (
                  SELECT 1
                  FROM MessageDeliveryEn mde
                  WHERE mde.message.id = m.id
                    AND mde.status = com.shiv.chat_bakend.enums.MessageStatusEnum.BLOCKED
              )
          )
        ORDER BY m.sentAt DESC, m.id DESC
    """)
    List<MessageHistoryRowDto> findLatestMessageForConversation(
            @Param("conversationId") Long conversationId,
            @Param("clearedAt") LocalDateTime clearedAt,
            @Param("userId") String userId,
            Pageable pageable
    );

    /**
     * Non-COUNT projection for fetching the latest visible message excluding per-user deleted IDs.
     */
    @Query("""
        SELECT new com.shiv.chat_bakend.dto.message.MessageHistoryRowDto(
            m.id,
            m.conversation.id,
            m.content,
            m.sender.userId,
            m.isDeletedForEveryOne,
            m.isEdited,
            m.editedAt,
            m.sentAt
        )
        FROM MessageEn m
        WHERE m.conversation.id = :conversationId
          AND (:clearedAt IS NULL OR m.sentAt > :clearedAt)
          AND m.id NOT IN :deletedMessageIds
          AND (
              m.sender.userId = :userId
              OR NOT EXISTS (
                  SELECT 1
                  FROM MessageDeliveryEn mde
                  WHERE mde.message.id = m.id
                    AND mde.status = com.shiv.chat_bakend.enums.MessageStatusEnum.BLOCKED
              )
          )
        ORDER BY m.sentAt DESC, m.id DESC
    """)
    List<MessageHistoryRowDto> findLatestMessageForConversationWithDeleted(
            @Param("conversationId") Long conversationId,
            @Param("clearedAt") LocalDateTime clearedAt,
            @Param("deletedMessageIds") Set<Long> deletedMessageIds,
            @Param("userId") String userId,
            Pageable pageable
    );

    @Query("""
        SELECT m
        FROM MessageEn m
        WHERE
            m.conversation.id = :conversationId
            AND (:clearedAt IS NULL OR m.sentAt > :clearedAt)
            AND m.id NOT IN :deletedMessageIds
            AND (
                m.sender.userId = :userId
                OR NOT EXISTS (
                    SELECT 1
                    FROM MessageDeliveryEn mde
                    WHERE mde.message.id = m.id
                      AND mde.status = com.shiv.chat_bakend.enums.MessageStatusEnum.BLOCKED
                )
            )
        ORDER BY m.sentAt DESC, m.id DESC
    """)
    Page<MessageEn> findMessagesOfConversationWithDeleted(
            @Param("conversationId") Long conversationId,
            @Param("clearedAt") LocalDateTime clearedAt,
            @Param("deletedMessageIds") Set<Long> deletedMessageIds,
            @Param("userId") String userId,
            Pageable pageable
    );

    @Query("""
        SELECT m
        FROM MessageEn m
        JOIN FETCH m.conversation
        JOIN FETCH m.receiver
        WHERE
            m.id = :messageId
            AND m.sender.userId = :userId
    """)
    Optional<MessageEn> findAuthorizedMessageForSender(
            @Param("userId") String userId,
            @Param("messageId") Long messageId
    );

    @Query("""
        SELECT m.id
        FROM MessageEn m
        WHERE
            m.id IN :messageIds
            AND (
                m.sender.userId = :userId
                OR m.receiver.userId = :userId
            )
    """)
    Set<Long> findAuthorizedMessageIds(
            @Param("messageIds") Set<Long> messageIds,
            @Param("userId") String userId
    );

    @Query("""
        SELECT m
        FROM MessageEn m
        WHERE
            m.id IN :messageIds
            AND (
                m.sender.userId = :userId
                OR m.receiver.userId = :userId
            )
    """)
    List<MessageEn> findAuthorizedMessages(
            @Param("userId") String userId,
            @Param("messageIds") Set<Long> messageIds
    );

    @Query("""
        SELECT m
        FROM MessageEn m
        WHERE
            m.conversation.id = :conversationId
            AND (:clearedAt IS NULL OR m.sentAt > :clearedAt)
            AND (
                m.sender.userId = :userId
                OR NOT EXISTS (
                    SELECT 1
                    FROM MessageDeliveryEn mde
                    WHERE mde.message.id = m.id
                      AND mde.status = com.shiv.chat_bakend.enums.MessageStatusEnum.BLOCKED
                )
            )
        ORDER BY m.sentAt DESC, m.id DESC
    """)
    Page<MessageEn> findMessagesOfConversation(
            @Param("conversationId") Long conversationId,
            @Param("clearedAt") LocalDateTime clearedAt,
            @Param("userId") String userId,
            Pageable pageable
    );

    @Query("""
        SELECT me
        FROM MessageEn me
        WHERE
            me.id = :messageId
            AND (
                me.sender.userId = :currentUserId
                OR me.receiver.userId = :currentUserId
            )
    """)
    Optional<MessageEn> findMessageForReaction(
            @Param("currentUserId") String userId,
            @Param("messageId") Long messageId
    );
}
