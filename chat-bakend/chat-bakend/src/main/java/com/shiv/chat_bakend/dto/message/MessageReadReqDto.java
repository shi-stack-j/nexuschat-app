package com.shiv.chat_bakend.dto.message;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
//Description :- This is use when someone sends the request to read the messages of the particular conversation
public class MessageReadReqDto {
    @NotNull(message = "Conversation id is not valid")
    @Min(value = 1, message = "Conversation id cannot be less then 1")
    private Long conversationId;

    /**
     * Optional cursor timestamp for fetching messages strictly older than (beforeSentAt, beforeId).
     * Must be provided together with {@link #beforeId}.
     */
    private LocalDateTime beforeSentAt;

    /**
     * Optional cursor message ID tie-breaker paired with {@link #beforeSentAt}.
     */
    @Min(value = 1, message = "Cursor message id cannot be less than 1")
    private Long beforeId;

    /**
     * Optional requested page size for cursor pagination (defaults to 50, capped at 100).
     */
    @Min(value = 1, message = "Page size must be at least 1")
    @Max(value = 100, message = "Page size cannot exceed 100")
    private Integer size;

    public MessageReadReqDto(Long conversationId) {
        this.conversationId = conversationId;
    }
}
