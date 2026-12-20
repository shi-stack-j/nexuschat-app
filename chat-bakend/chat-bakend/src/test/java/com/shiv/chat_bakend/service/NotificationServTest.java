package com.shiv.chat_bakend.service;

import com.shiv.chat_bakend.dto.ack.SentAckResDto;
import com.shiv.chat_bakend.dto.message.MessageResDto;
import com.shiv.chat_bakend.enums.MessageStatusEnum;
import com.shiv.chat_bakend.event.MessageDeliveredEvent;
import com.shiv.chat_bakend.event.MessageSentEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.lang.reflect.Method;
import java.util.concurrent.RejectedExecutionException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServTest {

    @Mock
    private SimpMessagingTemplate simpMessagingTemplate;
    @Mock
    private ConversationSerialExecutor conversationSerialExecutor;

    @InjectMocks
    private NotificationServ notificationServ;

    @Test
    void messageSentEventListenerUsesFallbackExecutionForPostTransactionPublish() throws Exception {
        Method method = NotificationServ.class.getMethod("handleMessageSentEvent", MessageSentEvent.class);
        TransactionalEventListener annotation = method.getAnnotation(TransactionalEventListener.class);
        assertNotNull(annotation);
        assertEquals(TransactionPhase.AFTER_COMMIT, annotation.phase());
        assertTrue(annotation.fallbackExecution(),
                "fallbackExecution=true is required because ChatSer publishes MessageSentEvent after sendMessage commits");
    }

    @Test
    void dispatchesSentAckAndMessageToReceiverWhenAccepted() {
        MessageResDto messageDto = new MessageResDto();
        messageDto.setMessageId(10L);
        messageDto.setConversationId(77L);
        messageDto.setSenderId("alice");
        messageDto.setContent("hi");
        messageDto.setStatus(MessageStatusEnum.SENT);

        SentAckResDto sentAck = SentAckResDto.builder()
                .messageId(10L)
                .conversationId(77L)
                .messageStatus(MessageStatusEnum.SENT)
                .messageTempId("tmp-1")
                .build();

        MessageSentEvent event = MessageSentEvent.builder()
                .messageResDto(messageDto)
                .sentAckResDto(sentAck)
                .senderId("alice")
                .receiverId("bob")
                .isBlocked(false)
                .build();

        when(conversationSerialExecutor.trySubmit(eq(77L), any(Runnable.class))).thenAnswer(inv -> {
            Runnable task = inv.getArgument(1);
            task.run();
            return ConversationSerialExecutor.SubmissionResult.SCHEDULED;
        });

        notificationServ.handleMessageSentEvent(event);

        verify(simpMessagingTemplate).convertAndSendToUser(eq("alice"), eq("/queue/notifications"), any());
        verify(simpMessagingTemplate).convertAndSendToUser(eq("bob"), eq("/queue/messages"), eq(messageDto));
    }

    @Test
    void doesNotForwardBlockedMessageToReceiver() {
        MessageResDto messageDto = new MessageResDto();
        messageDto.setMessageId(11L);
        messageDto.setConversationId(77L);
        messageDto.setStatus(MessageStatusEnum.BLOCKED);

        MessageSentEvent event = MessageSentEvent.builder()
                .messageResDto(messageDto)
                .sentAckResDto(SentAckResDto.builder().messageId(11L).conversationId(77L).build())
                .senderId("alice")
                .receiverId("bob")
                .isBlocked(true)
                .build();

        when(conversationSerialExecutor.trySubmit(eq(77L), any(Runnable.class))).thenAnswer(inv -> {
            inv.<Runnable>getArgument(1).run();
            return ConversationSerialExecutor.SubmissionResult.SCHEDULED;
        });

        notificationServ.handleMessageSentEvent(event);

        verify(simpMessagingTemplate).convertAndSendToUser(eq("alice"), eq("/queue/notifications"), any());
        verify(simpMessagingTemplate, never()).convertAndSendToUser(eq("bob"), eq("/queue/messages"), any());
    }

    @Test
    void propagatesExecutorRejectionExplicitly() {
        MessageResDto messageDto = new MessageResDto();
        messageDto.setMessageId(12L);
        messageDto.setConversationId(77L);

        MessageSentEvent event = MessageSentEvent.builder()
                .messageResDto(messageDto)
                .sentAckResDto(SentAckResDto.builder().messageId(12L).conversationId(77L).build())
                .senderId("alice")
                .receiverId("bob")
                .isBlocked(false)
                .build();

        when(conversationSerialExecutor.trySubmit(eq(77L), any(Runnable.class)))
                .thenReturn(ConversationSerialExecutor.SubmissionResult.REJECTED_PER_CONVERSATION_LIMIT);

        assertThrows(RejectedExecutionException.class, () -> notificationServ.handleMessageSentEvent(event));
        verifyNoInteractions(simpMessagingTemplate);
    }

    @Test
    void handlesDeliveredEventWithNullAckDto() {
        MessageDeliveredEvent event = new MessageDeliveredEvent(null, "alice", "bob", 55L);
        when(conversationSerialExecutor.trySubmit(eq(55L), any(Runnable.class))).thenAnswer(inv -> {
            inv.<Runnable>getArgument(1).run();
            return ConversationSerialExecutor.SubmissionResult.SCHEDULED;
        });

        notificationServ.handleMessageDeliveredEvent(event);

        verify(simpMessagingTemplate).convertAndSendToUser(eq("alice"), eq("/queue/notifications"), any());
    }
}
