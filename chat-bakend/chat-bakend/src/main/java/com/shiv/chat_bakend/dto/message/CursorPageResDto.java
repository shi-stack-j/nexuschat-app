package com.shiv.chat_bakend.dto.message;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Cursor-based pagination response envelope.
 * Preserves {@code content}, {@code last}, {@code empty}, and {@code numberOfElements}
 * for compatibility with existing clients while exposing explicit cursor metadata.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CursorPageResDto<T> {
    private List<T> content;
    private int size;
    private boolean hasMore;
    private LocalDateTime nextBeforeSentAt;
    private Long nextBeforeId;
    private boolean last;
    private int numberOfElements;
    private boolean empty;
}
