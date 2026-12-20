package com.shiv.chat_bakend.repository;

import com.shiv.chat_bakend.dto.conversation.DeletedMessageRefDto;
import com.shiv.chat_bakend.model.MessageVisibilityEn;
import com.shiv.chat_bakend.projection.MessageReactionVisibilityProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface MessageVisibilityRepo extends JpaRepository<MessageVisibilityEn,Long> {

    @Query("""
    SELECT new com.shiv.chat_bakend.dto.conversation.DeletedMessageRefDto(
        mv.message.conversation.id,
        mv.message.id,
        mv.deletedAt
    )
    FROM MessageVisibilityEn mv
    WHERE mv.user.userId = :userId
      AND mv.message.conversation.id IN :conversationIds
    """)
    List<DeletedMessageRefDto> findDeletedMessageRefsForConversations(
            @Param("userId") String userId,
            @Param("conversationIds") Set<Long> conversationIds
    );

    @Query("""
    SELECT mv.message.id
    FROM MessageVisibilityEn mv
    WHERE
        mv.user.userId = :userId
    AND
        mv.message.id IN :messageIds
    """)
    Set<Long> findAlreadyDeletedMessageIds(
            @Param("userId") String userId,
            @Param("messageIds") Set<Long> messageIds
    );

    @Query("""
    SELECT mv.message.id
    FROM MessageVisibilityEn mv
    WHERE
        mv.user.userId = :userId
    AND
        mv.message.conversation.id = :conversationId
    AND 
        (
            :clearedAt IS NULL
            OR 
            mv.deletedAt > :clearedAt
        )
    """)
    Set<Long> findDeletedMessageIds(
            @Param("userId") String userId,
            @Param("conversationId") Long conversationId,
            @Param("clearedAt")LocalDateTime clearedAt
    );

    @Query("""
    SELECT CASE
        WHEN COUNT(mv) > 0 THEN true
        ELSE false
    END
    FROM MessageVisibilityEn mv
    WHERE
            mv.message.id = :messageId
        AND
            mv.user.userId = :userId
    """)
    boolean checkIsDeleted(
            @Param("userId")String userId,
            @Param("messageId")Long messageId
    );

    /**
     * Checks whether the message is deleted for the current user
     * or hidden due to a conversation clear operation.
     * Returns both visibility states as a projection.
     */
    @Query("""
    SELECT
        CASE
            WHEN EXISTS (
                SELECT 1
                FROM MessageVisibilityEn mv
                WHERE mv.message.id = :messageId
                  AND mv.user.userId = :currentUserId
            )
            THEN true
            ELSE false
        END AS deletedForMe,

        CASE
            WHEN EXISTS (
                SELECT 1
                FROM ConversationVisibilityEn cv
                WHERE cv.conversation.id = (
                    SELECT m.conversation.id
                    FROM MessageEn m
                    WHERE m.id = :messageId
                )
                AND cv.user.userId = :currentUserId
                AND cv.clearedAt >= (
                    SELECT m.sentAt
                    FROM MessageEn m
                    WHERE m.id = :messageId
                )
            )
            THEN true
            ELSE false
        END AS clearedFromConversation
    """)
    MessageReactionVisibilityProjection findReactionVisibility(
            @Param("messageId") Long messageId,
            @Param("currentUserId") String currentUserId
    );
}
