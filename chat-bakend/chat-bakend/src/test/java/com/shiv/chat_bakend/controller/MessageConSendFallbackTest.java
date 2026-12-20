package com.shiv.chat_bakend.controller;

import com.shiv.chat_bakend.dto.message.MessageReqDto;
import com.shiv.chat_bakend.dto.message.MessageResDto;
import com.shiv.chat_bakend.enums.MessageStatusEnum;
import com.shiv.chat_bakend.repository.ConversationRepo;
import com.shiv.chat_bakend.service.ChatSer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MessageConSendFallbackTest {

    @Mock
    private ChatSer chatSer;
    @Mock
    private ConversationRepo conversationRepo;

    @InjectMocks
    private MessageCon messageCon;

    private static Principal principal(String name) {
        return () -> name;
    }

    @Test
    void persistsMessageAndReturnsCreatedDtoForAuthorizedParticipant() {
        MessageReqDto req = new MessageReqDto();
        req.setReceiver("bob");
        req.setContent("Hello via REST fallback");
        req.setTempMessageId("tmp-42");

        MessageResDto persisted = new MessageResDto();
        persisted.setMessageId(501L);
        persisted.setConversationId(10L);
        persisted.setSenderId("alice");
        persisted.setContent("Hello via REST fallback");
        persisted.setStatus(MessageStatusEnum.SENT);
        persisted.setReceivedAt(LocalDateTime.of(2026, 12, 20, 12, 10, 0));

        when(conversationRepo.existsConversationForUser(10L, "alice")).thenReturn(true);
        when(conversationRepo.findReceiver(10L, "alice")).thenReturn(Optional.of("bob"));
        when(chatSer.handleMessage(req, "alice")).thenReturn(persisted);

        ResponseEntity<?> response = messageCon.sendMessage(10L, req, principal("alice"));

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertSame(persisted, response.getBody());
        verify(chatSer, times(1)).handleMessage(req, "alice");
    }

    @Test
    void preservesBlockedStatusReturnedByChatService() {
        MessageReqDto req = new MessageReqDto();
        req.setReceiver("bob");
        req.setContent("Blocked test");

        MessageResDto blocked = new MessageResDto();
        blocked.setMessageId(502L);
        blocked.setConversationId(10L);
        blocked.setSenderId("alice");
        blocked.setStatus(MessageStatusEnum.BLOCKED);

        when(conversationRepo.existsConversationForUser(10L, "alice")).thenReturn(true);
        when(conversationRepo.findReceiver(10L, "alice")).thenReturn(Optional.of("bob"));
        when(chatSer.handleMessage(req, "alice")).thenReturn(blocked);

        ResponseEntity<?> response = messageCon.sendMessage(10L, req, principal("alice"));

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertEquals(MessageStatusEnum.BLOCKED, ((MessageResDto) response.getBody()).getStatus());
        verify(chatSer, times(1)).handleMessage(req, "alice");
    }

    @Test
    void rejectsUnauthenticatedRequestWithoutPersisting() {
        MessageReqDto req = new MessageReqDto();
        req.setReceiver("bob");
        req.setContent("Hi");

        ResponseEntity<?> response = messageCon.sendMessage(10L, req, null);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        verifyNoInteractions(conversationRepo, chatSer);
    }

    @Test
    void rejectsInvalidConversationIdWithoutPersisting() {
        MessageReqDto req = new MessageReqDto();
        req.setReceiver("bob");
        req.setContent("Hi");

        ResponseEntity<?> response = messageCon.sendMessage(0L, req, principal("alice"));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verifyNoInteractions(conversationRepo, chatSer);
    }

    @Test
    void rejectsUnauthorizedConversationWithoutPersisting() {
        MessageReqDto req = new MessageReqDto();
        req.setReceiver("bob");
        req.setContent("Hi");

        when(conversationRepo.existsConversationForUser(99L, "alice")).thenReturn(false);

        ResponseEntity<?> response = messageCon.sendMessage(99L, req, principal("alice"));

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        verifyNoInteractions(chatSer);
    }

    @Test
    void rejectsMismatchedReceiverForConversation() {
        MessageReqDto req = new MessageReqDto();
        req.setReceiver("mallory");
        req.setContent("Hi");

        when(conversationRepo.existsConversationForUser(10L, "alice")).thenReturn(true);
        when(conversationRepo.findReceiver(10L, "alice")).thenReturn(Optional.of("bob"));

        ResponseEntity<?> response = messageCon.sendMessage(10L, req, principal("alice"));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verifyNoInteractions(chatSer);
    }
}
