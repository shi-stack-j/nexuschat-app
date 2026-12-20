package com.shiv.chat_bakend.security;

import com.shiv.chat_bakend.controller.TestCon;
import com.shiv.chat_bakend.dto.message.MarkReadReqDto;
import com.shiv.chat_bakend.dto.message.MessageEditReqDto;
import com.shiv.chat_bakend.dto.reaction.MessageReactionReqDto;
import com.shiv.chat_bakend.model.UserEn;
import com.shiv.chat_bakend.repository.*;
import com.shiv.chat_bakend.service.*;
import com.shiv.chat_bakend.validation.EmojiValidator;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;

import java.security.Principal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthorizationAndIdorTest {

    private static Principal principal(String name) {
        return () -> name;
    }

    private static Message<byte[]> stompMessage(StompCommand command, String destination, Principal user, String authHeader) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        if (destination != null) {
            accessor.setDestination(destination);
        }
        if (user != null) {
            accessor.setUser(user);
        }
        if (authHeader != null) {
            accessor.setNativeHeader("Authorization", authHeader);
        }
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    @Test
    void testConPreventsCrossUserAndCrossConversationIdor() {
        TestCon testCon = new TestCon();
        MessageDeliveryRepo deliveryRepo = mock(MessageDeliveryRepo.class);
        ConversationRepo conversationRepo = mock(ConversationRepo.class);
        ReflectionTestUtils.setField(testCon, "messageDeliveryRepo", deliveryRepo);
        ReflectionTestUtils.setField(testCon, "conversationRepo", conversationRepo);

        // Missing principal rejected
        assertThrows(AccessDeniedException.class, () -> testCon.getCount(10L, "alice", null));

        // User A querying User B's unread count rejected
        assertThrows(AccessDeniedException.class, () -> testCon.getCount(10L, "bob", principal("alice")));

        // User A querying non-member conversation rejected
        when(conversationRepo.existsConversationForUser(99L, "alice")).thenReturn(false);
        assertThrows(AccessDeniedException.class, () -> testCon.getCount(99L, "alice", principal("alice")));

        // User A querying own member conversation allowed
        when(conversationRepo.existsConversationForUser(10L, "alice")).thenReturn(true);
        when(deliveryRepo.countUnreadMessagesByConversation("alice", 10L, null)).thenReturn(3L);
        var resp = testCon.getCount(10L, "alice", principal("alice"));
        assertEquals(200, resp.getStatusCode().value());
        assertEquals(3L, resp.getBody());
    }

    @Test
    void deliverySerDeniesUnauthorizedConversationReadAndCount() {
        MessageDeliverySer service = new MessageDeliverySer();
        ConversationRepo conversationRepo = mock(ConversationRepo.class);
        UserRep userRep = mock(UserRep.class);
        CurrentUserSer currentUserSer = mock(CurrentUserSer.class);
        ReflectionTestUtils.setField(service, "conversationRepo", conversationRepo);
        ReflectionTestUtils.setField(service, "userRep", userRep);
        ReflectionTestUtils.setField(service, "currentUserSer", currentUserSer);

        when(currentUserSer.getUserId()).thenReturn("alice");
        when(userRep.existsByUserIdAndDeletedFalseAndIsActiveTrue("alice")).thenReturn(true);
        when(conversationRepo.existsConversationForUser(99L, "alice")).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> service.getUnreadCountsOfConversation(99L));

        MarkReadReqDto markRead = new MarkReadReqDto();
        markRead.setConversationId(99L);
        assertThrows(AccessDeniedException.class, () -> service.markAsRead(markRead));
    }

    @Test
    void conversationVisibilitySerDeniesNonParticipantClearAndRead() {
        ConversationVisibilitySer service = new ConversationVisibilitySer();
        ConversationRepo conversationRepo = mock(ConversationRepo.class);
        ConversationVisibilityRepo visibilityRepo = mock(ConversationVisibilityRepo.class);
        CurrentUserSer currentUserSer = mock(CurrentUserSer.class);
        ReflectionTestUtils.setField(service, "conversationRepo", conversationRepo);
        ReflectionTestUtils.setField(service, "conversationVisibilityRepo", visibilityRepo);
        ReflectionTestUtils.setField(service, "currentUserSer", currentUserSer);

        when(currentUserSer.getUserId()).thenReturn("alice");
        when(conversationRepo.existsConversationForUser(99L, "alice")).thenReturn(false);
        when(conversationRepo.findAuthorizedConversation(99L, "alice")).thenReturn(Optional.empty());
        when(visibilityRepo.findClearConversation(99L, "alice")).thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class, () -> service.getClearConversation(99L));
        assertThrows(AccessDeniedException.class, () -> service.clearConversation(99L));
    }

    @Test
    void messageSerDeniesEditingOrDeletingAnotherUsersMessage() {
        MessageSer service = new MessageSer();
        MessageRepo messageRepo = mock(MessageRepo.class);
        CurrentUserSer currentUserSer = mock(CurrentUserSer.class);
        ReflectionTestUtils.setField(service, "messageRepo", messageRepo);
        ReflectionTestUtils.setField(service, "currentUserSer", currentUserSer);

        when(currentUserSer.getUserId()).thenReturn("alice");
        when(messageRepo.findAuthorizedMessageForSender("alice", 555L)).thenReturn(Optional.empty());

        MessageEditReqDto editDto = new MessageEditReqDto();
        editDto.setMessageId(555L);
        editDto.setNewContent("Tampered");

        assertThrows(AccessDeniedException.class, () -> service.editMessage(editDto));
        assertThrows(AccessDeniedException.class, () -> service.deleteFromEveryOne(555L));
    }

    @Test
    void messageReactionSerDeniesReactionOnUnauthorizedMessage() {
        MessageReactionSer service = new MessageReactionSer();
        MessageRepo messageRepo = mock(MessageRepo.class);
        UserRep userRep = mock(UserRep.class);
        CurrentUserSer currentUserSer = mock(CurrentUserSer.class);
        EmojiValidator emojiValidator = mock(EmojiValidator.class);
        ReflectionTestUtils.setField(service, "messageRepo", messageRepo);
        ReflectionTestUtils.setField(service, "userRep", userRep);
        ReflectionTestUtils.setField(service, "currentUserSer", currentUserSer);
        ReflectionTestUtils.setField(service, "emojiValidator", emojiValidator);

        UserEn alice = new UserEn();
        alice.setUserId("alice");
        when(currentUserSer.getUserId()).thenReturn("alice");
        when(userRep.findByUserId("alice")).thenReturn(Optional.of(alice));
        when(messageRepo.findMessageForReaction("alice", 777L)).thenReturn(Optional.empty());

        MessageReactionReqDto req = new MessageReactionReqDto();
        req.setMessageId(777L);
        req.setEmoji("👍");

        assertThrows(AccessDeniedException.class, () -> service.addOrUpdateReaction(req));
        assertThrows(AccessDeniedException.class, () -> service.deleteReaction(777L));
    }

    @Test
    void jwtChannelInterceptorEnforcesConnectSubscribeAndSendAuthorization() {
        JwtChannelInterceptor interceptor = new JwtChannelInterceptor();
        JwtService jwtService = mock(JwtService.class);
        CustomUserDetailsService uds = mock(CustomUserDetailsService.class);
        ReflectionTestUtils.setField(interceptor, "jwtSer", jwtService);
        ReflectionTestUtils.setField(interceptor, "customUserDetailsService", uds);

        // CONNECT without Bearer header rejected
        assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(stompMessage(StompCommand.CONNECT, null, null, null), null));

        // CONNECT with invalid/enrollment token rejected
        UserEn alice = new UserEn();
        alice.setUserId("alice");
        alice.setActive(true);
        CustomUserDetails aliceDetails = new CustomUserDetails(alice);
        when(jwtService.extractUserName("bad-token")).thenReturn("alice");
        when(uds.loadUserByUsername("alice")).thenReturn(aliceDetails);
        when(jwtService.validateToken("bad-token", aliceDetails)).thenReturn(false);
        assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(stompMessage(StompCommand.CONNECT, null, null, "Bearer bad-token"), null));

        // CONNECT with valid token sets Principal
        when(jwtService.extractUserName("good-token")).thenReturn("alice");
        when(jwtService.validateToken("good-token", aliceDetails)).thenReturn(true);
        Message<?> connected = interceptor.preSend(stompMessage(StompCommand.CONNECT, null, null, "Bearer good-token"), null);
        assertNotNull(StompHeaderAccessor.wrap(connected).getUser());

        Principal authUser = new UsernamePasswordAuthenticationToken(aliceDetails, null, List.of());

        // Allowed user-scoped subscriptions
        assertDoesNotThrow(() -> interceptor.preSend(stompMessage(StompCommand.SUBSCRIBE, "/user/queue/messages", authUser, null), null));
        assertDoesNotThrow(() -> interceptor.preSend(stompMessage(StompCommand.SUBSCRIBE, "/user/queue/notifications", authUser, null), null));
        assertDoesNotThrow(() -> interceptor.preSend(stompMessage(StompCommand.SUBSCRIBE, "/user/queue/notification", authUser, null), null));

        // Unauthorized / cross-user / broadcast subscriptions rejected
        assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(stompMessage(StompCommand.SUBSCRIBE, "/user/victim/queue/messages", authUser, null), null));
        assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(stompMessage(StompCommand.SUBSCRIBE, "/user/victim/queue/notifications", authUser, null), null));
        assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(stompMessage(StompCommand.SUBSCRIBE, "/topic/public", authUser, null), null));
        assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(stompMessage(StompCommand.SUBSCRIBE, "/user/queue/messages", null, null), null));

        // Unauthenticated SEND rejected
        assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(stompMessage(StompCommand.SEND, "/app/chat", null, null), null));
    }
}
