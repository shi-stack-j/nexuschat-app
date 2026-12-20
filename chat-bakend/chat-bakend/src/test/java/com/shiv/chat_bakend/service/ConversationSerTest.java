package com.shiv.chat_bakend.service;

import com.shiv.chat_bakend.dto.conversation.ConversationSummaryResDto;
import com.shiv.chat_bakend.dto.conversation.ConversationUnreadCountDto;
import com.shiv.chat_bakend.dto.conversation.UserBlockPairDto;
import com.shiv.chat_bakend.dto.message.MessageHistoryRowDto;
import com.shiv.chat_bakend.model.ConversationEn;
import com.shiv.chat_bakend.model.UserEn;
import com.shiv.chat_bakend.repository.ConversationRepo;
import com.shiv.chat_bakend.repository.ConversationVisibilityRepo;
import com.shiv.chat_bakend.repository.MessageDeliveryRepo;
import com.shiv.chat_bakend.repository.MessageRepo;
import com.shiv.chat_bakend.repository.MessageVisibilityRepo;
import com.shiv.chat_bakend.repository.UserBlockRepo;
import com.shiv.chat_bakend.repository.UserRep;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConversationSerTest {

    @Mock
    private ConversationVisibilityRepo conversationVisibilityRepo;
    @Mock
    private ConversationRepo conversationRepo;
    @Mock
    private UserRep userRep;
    @Mock
    private MessageRepo messageRepo;
    @Mock
    private MessageDeliveryRepo messageDeliveryRepo;
    @Mock
    private OnlinePresenceSer onlinePresenceSer;
    @Mock
    private CurrentUserSer currentUserSer;
    @Mock
    private MessageVisibilityRepo messageVisibilityRepo;
    @Mock
    private UserBlockRepo userBlockRepo;

    @InjectMocks
    private ConversationSer conversationSer;

    @Test
    void batchesSummaryQueriesAndSkipsRedundantUserLookup() {
        UserEn alice = new UserEn();
        alice.setUserId("alice");
        alice.setNickName("Alice");
        UserEn bob = new UserEn();
        bob.setUserId("bob");
        bob.setNickName("Bob");
        UserEn carol = new UserEn();
        carol.setUserId("carol");
        carol.setNickName("Carol");

        ConversationEn c1 = new ConversationEn();
        c1.setId(1L);
        c1.setUserOne(alice);
        c1.setUserTwo(bob);
        ConversationEn c2 = new ConversationEn();
        c2.setId(2L);
        c2.setUserOne(alice);
        c2.setUserTwo(carol);

        PageRequest pageable = PageRequest.of(0, 20);
        when(currentUserSer.getUserId()).thenReturn("alice");
        when(conversationRepo.findUserConversations("alice", pageable))
                .thenReturn(new PageImpl<>(List.of(c1, c2), pageable, 2));
        when(conversationVisibilityRepo.findClearConversations(Set.of(1L, 2L), "alice")).thenReturn(List.of());
        when(messageVisibilityRepo.findDeletedMessageRefsForConversations("alice", Set.of(1L, 2L))).thenReturn(List.of());
        when(messageDeliveryRepo.countUnreadMessagesByConversations("alice", Set.of(1L, 2L)))
                .thenReturn(List.of(new ConversationUnreadCountDto(1L, 3L)));
        when(userBlockRepo.findBlockPairsForUser("alice", Set.of("bob", "carol")))
                .thenReturn(List.of(new UserBlockPairDto("alice", "carol")));
        when(onlinePresenceSer.isOnline("bob")).thenReturn(true);

        LocalDateTime t1 = LocalDateTime.of(2026, 12, 20, 9, 0, 0);
        when(messageRepo.findLatestMessageForConversation(eq(1L), isNull(), eq("alice"), eq(PageRequest.of(0, 1))))
                .thenReturn(List.of(new MessageHistoryRowDto(100L, 1L, "Hey Alice", "bob", false, false, null, t1)));
        when(messageRepo.findLatestMessageForConversation(eq(2L), isNull(), eq("alice"), eq(PageRequest.of(0, 1))))
                .thenReturn(List.of());

        ResponseEntity<?> response = conversationSer.getConversationSummary(pageable);
        @SuppressWarnings("unchecked")
        Page<ConversationSummaryResDto> page = (Page<ConversationSummaryResDto>) response.getBody();
        assertNotNull(page);
        assertEquals(2, page.getContent().size());

        ConversationSummaryResDto s1 = page.getContent().get(0);
        assertEquals(1L, s1.getConversationId());
        assertEquals("Hey Alice", s1.getLastMessage());
        assertEquals(3L, s1.getUnreadCount());
        assertTrue(s1.getReceiver().isOnline());
        assertFalse(s1.isOtherUserBlocked());

        ConversationSummaryResDto s2 = page.getContent().get(1);
        assertEquals(2L, s2.getConversationId());
        assertEquals("", s2.getLastMessage());
        assertEquals(0L, s2.getUnreadCount());
        assertFalse(s2.getReceiver().isOnline(), "Blocked user must appear offline");
        assertTrue(s2.isOtherUserBlocked());

        // Verify N+1 queries were replaced by single batched lookups
        verify(conversationVisibilityRepo, times(1)).findClearConversations(Set.of(1L, 2L), "alice");
        verify(messageVisibilityRepo, times(1)).findDeletedMessageRefsForConversations("alice", Set.of(1L, 2L));
        verify(messageDeliveryRepo, times(1)).countUnreadMessagesByConversations("alice", Set.of(1L, 2L));
        verify(userBlockRepo, times(1)).findBlockPairsForUser("alice", Set.of("bob", "carol"));
        verifyNoInteractions(userRep);
        verify(messageDeliveryRepo, never()).countUnreadMessagesByConversation(anyString(), anyLong(), any());
    }
}
