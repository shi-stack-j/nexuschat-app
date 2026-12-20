package com.shiv.chat_bakend.service;

import com.shiv.chat_bakend.dto.message.CursorPageResDto;
import com.shiv.chat_bakend.dto.message.MessageDeliveryStatusDto;
import com.shiv.chat_bakend.dto.message.MessageHistoryRowDto;
import com.shiv.chat_bakend.dto.message.MessageReadReqDto;
import com.shiv.chat_bakend.dto.message.MessageResDto;
import com.shiv.chat_bakend.enums.MessageStatusEnum;
import com.shiv.chat_bakend.model.ConversationVisibilityEn;
import com.shiv.chat_bakend.repository.ConversationRepo;
import com.shiv.chat_bakend.repository.ConversationVisibilityRepo;
import com.shiv.chat_bakend.repository.MessageDeliveryRepo;
import com.shiv.chat_bakend.repository.MessageReactionRepo;
import com.shiv.chat_bakend.repository.MessageRepo;
import com.shiv.chat_bakend.repository.MessageVisibilityRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MessageSerCursorPaginationTest {

    @Mock
    private MessageRepo messageRepo;
    @Mock
    private ConversationRepo conversationRepo;
    @Mock
    private CurrentUserSer currentUserSer;
    @Mock
    private ConversationVisibilityRepo conversationVisibilityRepo;
    @Mock
    private MessageVisibilityRepo messageVisibilityRepo;
    @Mock
    private MessageDeliveryRepo messageDeliveryRepo;
    @Mock
    private MessageReactionRepo messageReactionRepo;

    @InjectMocks
    private MessageSer messageSer;

    private static final String USER_ID = "alice";
    private static final Long CONV_ID = 101L;

    @BeforeEach
    void setUp() {
        lenient().when(currentUserSer.getUserId()).thenReturn(USER_ID);
        lenient().when(conversationRepo.existsConversationForUser(CONV_ID, USER_ID)).thenReturn(true);
        lenient().when(conversationVisibilityRepo.findClearConversation(CONV_ID, USER_ID)).thenReturn(Optional.empty());
        lenient().when(messageVisibilityRepo.findDeletedMessageIds(eq(USER_ID), eq(CONV_ID), isNull())).thenReturn(Set.of());
        lenient().when(messageReactionRepo.findReactionsByMessageIds(anyList())).thenReturn(List.of());
    }

    @Test
    void fetches51RecordsToReturn50WithHasMoreAndCursor() {
        LocalDateTime base = LocalDateTime.of(2026, 12, 20, 10, 0, 0);
        List<MessageHistoryRowDto> rows = new ArrayList<>();
        for (int i = 51; i >= 1; i--) {
            rows.add(new MessageHistoryRowDto(
                    (long) i, CONV_ID, "msg-" + i, USER_ID, false, false, null, base.plusSeconds(i)
            ));
        }

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        when(messageRepo.findMessagesByCursor(eq(CONV_ID), isNull(), eq(USER_ID), isNull(), isNull(), pageableCaptor.capture()))
                .thenReturn(rows);
        when(messageDeliveryRepo.findStatusesByMessageIds(anySet())).thenReturn(List.of());

        ResponseEntity<?> response = messageSer.getLatestConversationMessages(new MessageReadReqDto(CONV_ID), PageRequest.of(0, 50));

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(0, pageableCaptor.getValue().getPageNumber(), "Cursor query must never use OFFSET");
        assertEquals(51, pageableCaptor.getValue().getPageSize(), "Must fetch size+1 (51) to compute hasMore");

        @SuppressWarnings("unchecked")
        CursorPageResDto<MessageResDto> body = (CursorPageResDto<MessageResDto>) response.getBody();
        assertNotNull(body);
        assertEquals(50, body.getContent().size());
        assertEquals(50, body.getNumberOfElements());
        assertEquals(50, body.getSize());
        assertTrue(body.isHasMore());
        assertFalse(body.isLast());
        assertFalse(body.isEmpty());
        assertEquals(51L, body.getContent().get(0).getMessageId());
        assertEquals(2L, body.getContent().get(49).getMessageId());
        assertEquals(2L, body.getNextBeforeId());
        assertEquals(base.plusSeconds(2), body.getNextBeforeSentAt());
    }

    @Test
    void exactPageBoundaryOf50SetsHasMoreFalseAndNullCursor() {
        LocalDateTime base = LocalDateTime.of(2026, 12, 20, 10, 0, 0);
        List<MessageHistoryRowDto> rows = new ArrayList<>();
        for (int i = 50; i >= 1; i--) {
            rows.add(new MessageHistoryRowDto(
                    (long) i, CONV_ID, "msg-" + i, "bob", false, false, null, base.plusSeconds(i)
            ));
        }

        when(messageRepo.findMessagesByCursor(eq(CONV_ID), isNull(), eq(USER_ID), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(rows);

        ResponseEntity<?> response = messageSer.getConversationMessagesByCursor(CONV_ID, null, null, 50);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        @SuppressWarnings("unchecked")
        CursorPageResDto<MessageResDto> body = (CursorPageResDto<MessageResDto>) response.getBody();
        assertNotNull(body);
        assertEquals(50, body.getContent().size());
        assertFalse(body.isHasMore());
        assertTrue(body.isLast());
        assertNull(body.getNextBeforeId());
        assertNull(body.getNextBeforeSentAt());
    }

    @Test
    void equalTimestampsUseIdTieBreakerForCursorPagination() {
        LocalDateTime sameTime = LocalDateTime.of(2026, 12, 20, 12, 0, 0);
        List<MessageHistoryRowDto> page1Rows = List.of(
                new MessageHistoryRowDto(10L, CONV_ID, "m10", "bob", false, false, null, sameTime),
                new MessageHistoryRowDto(9L, CONV_ID, "m9", "bob", false, false, null, sameTime),
                new MessageHistoryRowDto(8L, CONV_ID, "m8", "bob", false, false, null, sameTime)
        );
        List<MessageHistoryRowDto> page2Rows = List.of(
                new MessageHistoryRowDto(8L, CONV_ID, "m8", "bob", false, false, null, sameTime),
                new MessageHistoryRowDto(7L, CONV_ID, "m7", "bob", false, false, null, sameTime)
        );

        when(messageRepo.findMessagesByCursor(eq(CONV_ID), isNull(), eq(USER_ID), isNull(), isNull(), eq(PageRequest.of(0, 3))))
                .thenReturn(page1Rows);
        when(messageRepo.findMessagesByCursor(eq(CONV_ID), isNull(), eq(USER_ID), eq(sameTime), eq(9L), eq(PageRequest.of(0, 3))))
                .thenReturn(page2Rows);

        @SuppressWarnings("unchecked")
        CursorPageResDto<MessageResDto> p1 = (CursorPageResDto<MessageResDto>) messageSer
                .getConversationMessagesByCursor(CONV_ID, null, null, 2).getBody();
        assertNotNull(p1);
        assertTrue(p1.isHasMore());
        assertEquals(List.of(10L, 9L), p1.getContent().stream().map(MessageResDto::getMessageId).toList());
        assertEquals(sameTime, p1.getNextBeforeSentAt());
        assertEquals(9L, p1.getNextBeforeId());

        @SuppressWarnings("unchecked")
        CursorPageResDto<MessageResDto> p2 = (CursorPageResDto<MessageResDto>) messageSer
                .getConversationMessagesByCursor(CONV_ID, p1.getNextBeforeSentAt(), p1.getNextBeforeId(), 2).getBody();
        assertNotNull(p2);
        assertFalse(p2.isHasMore());
        assertEquals(List.of(8L, 7L), p2.getContent().stream().map(MessageResDto::getMessageId).toList());
    }

    @Test
    void mergesDuplicateDeliveryRowsWithoutCrashing() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 20, 12, 5, 0);
        when(messageRepo.findMessagesByCursor(eq(CONV_ID), isNull(), eq(USER_ID), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(List.of(new MessageHistoryRowDto(55L, CONV_ID, "hello", USER_ID, false, false, null, now)));
        when(messageDeliveryRepo.findStatusesByMessageIds(Set.of(55L)))
                .thenReturn(List.of(
                        new MessageDeliveryStatusDto(55L, MessageStatusEnum.SENT),
                        new MessageDeliveryStatusDto(55L, MessageStatusEnum.READ)
                ));

        @SuppressWarnings("unchecked")
        CursorPageResDto<MessageResDto> body = (CursorPageResDto<MessageResDto>) messageSer
                .getConversationMessagesByCursor(CONV_ID, null, null, 50).getBody();
        assertNotNull(body);
        assertEquals(1, body.getContent().size());
        assertEquals(MessageStatusEnum.READ, body.getContent().get(0).getStatus());
    }

    @Test
    void rejectsPartialOrMissingCursorPair() {
        MessageReadReqDto onlyTimestamp = new MessageReadReqDto(CONV_ID, LocalDateTime.now(), null, 50);
        ResponseEntity<?> r1 = messageSer.getLatestConversationMessages(onlyTimestamp, PageRequest.of(0, 50));
        assertEquals(HttpStatus.BAD_REQUEST, r1.getStatusCode());

        MessageReadReqDto onlyId = new MessageReadReqDto(CONV_ID, null, 12L, 50);
        ResponseEntity<?> r2 = messageSer.getLatestConversationMessages(onlyId, PageRequest.of(0, 50));
        assertEquals(HttpStatus.BAD_REQUEST, r2.getStatusCode());

        ResponseEntity<?> r3 = messageSer.getConversationMessagesByCursor(CONV_ID, LocalDateTime.now(), 0L, 50);
        assertEquals(HttpStatus.BAD_REQUEST, r3.getStatusCode());

        verifyNoInteractions(messageRepo);
    }

    @Test
    void rejectsUnauthorizedConversationAccess() {
        when(conversationRepo.existsConversationForUser(999L, USER_ID)).thenReturn(false);

        ResponseEntity<?> response = messageSer.getConversationMessagesByCursor(999L, null, null, 50);
        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        verifyNoInteractions(messageRepo);
    }

    @Test
    void usesDeletedMessageFilteredQueryWhenVisibilityRowsExist() {
        LocalDateTime clearedAt = LocalDateTime.of(2026, 12, 19, 0, 0, 0);
        ConversationVisibilityEn vis = ConversationVisibilityEn.builder().clearedAt(clearedAt).build();
        when(conversationVisibilityRepo.findClearConversation(CONV_ID, USER_ID)).thenReturn(Optional.of(vis));
        when(messageVisibilityRepo.findDeletedMessageIds(USER_ID, CONV_ID, clearedAt)).thenReturn(Set.of(5L, 6L));
        when(messageRepo.findMessagesByCursorWithDeleted(eq(CONV_ID), eq(clearedAt), eq(Set.of(5L, 6L)), eq(USER_ID), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(List.of());

        @SuppressWarnings("unchecked")
        CursorPageResDto<MessageResDto> body = (CursorPageResDto<MessageResDto>) messageSer
                .getConversationMessagesByCursor(CONV_ID, null, null, 50).getBody();
        assertNotNull(body);
        assertTrue(body.isEmpty());
        assertFalse(body.isHasMore());
        verify(messageRepo).findMessagesByCursorWithDeleted(eq(CONV_ID), eq(clearedAt), eq(Set.of(5L, 6L)), eq(USER_ID), isNull(), isNull(), eq(PageRequest.of(0, 51)));
    }
}
