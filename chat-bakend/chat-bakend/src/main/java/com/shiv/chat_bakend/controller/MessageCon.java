package com.shiv.chat_bakend.controller;
import com.shiv.chat_bakend.dto.message.MarkReadReqDto;
import com.shiv.chat_bakend.dto.message.MessageEditReqDto;
import com.shiv.chat_bakend.dto.message.MessageReadReqDto;
import com.shiv.chat_bakend.dto.message.MessageReqDto;
import com.shiv.chat_bakend.dto.message.MessageResDto;
import com.shiv.chat_bakend.repository.ConversationRepo;
import com.shiv.chat_bakend.service.ChatSer;
import com.shiv.chat_bakend.service.MessageDeliverySer;
import com.shiv.chat_bakend.service.MessageSer;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.Optional;

@RestController
@RequestMapping("/messages")
//Description :- This controller is used to manage the request regarding the message related services
public class MessageCon {
    @Autowired
    private MessageSer messageSer;
    @Autowired
    private MessageDeliverySer messageDeliverySer;
    @Autowired
    private ChatSer chatSer;
    @Autowired
    private ConversationRepo conversationRepo;


//    Checked
//    This method will return the counts of all the unread messages
    @GetMapping("/get/unreadCounts")
    public ResponseEntity<?> getUnreadCounts(

    ){
        return messageDeliverySer.getUnreadCountsOfUser();
    }
//    This method is used to mark the message as read
//    Checked
    @PostMapping("/mark/read")
    public ResponseEntity<?> markAsRead(
            @Valid @RequestBody MarkReadReqDto markReadReqDto
    ){
        System.out.println("calling thr mark read controller....");
        if(markReadReqDto==null)return ResponseEntity.badRequest().body("Request object is not valid");
        return messageDeliverySer.markAsRead(markReadReqDto);
    }
//    This method is used fetch the last messages of the conversations
//    Checked
    @PostMapping("/get/latestMessages")
    public ResponseEntity<?> getLatestConversationMessages(
            @Valid @RequestBody MessageReadReqDto messageReadReqDto,
            @PageableDefault(
                    page = 0,
                    size = 50,
                    sort = "sentAt",
                    direction = Sort.Direction.DESC
            ) Pageable pageable
    ) {
        if (messageReadReqDto == null) return ResponseEntity.badRequest().body("Read Request is not valid");
        return messageSer.getLatestConversationMessages(messageReadReqDto, pageable);
    }

    @PostMapping("/get/cursorMessages")
    public ResponseEntity<?> getConversationMessagesByCursor(
            @Valid @RequestBody MessageReadReqDto messageReadReqDto
    ) {
        if (messageReadReqDto == null) return ResponseEntity.badRequest().body("Read Request is not valid");
        return messageSer.getConversationMessagesByCursor(
                messageReadReqDto.getConversationId(),
                messageReadReqDto.getBeforeSentAt(),
                messageReadReqDto.getBeforeId(),
                messageReadReqDto.getSize()
        );
    }
    /**
     * REST fallback for sending messages when WebSocket/STOMP is unavailable.
     * Reuses the same block checks, persistence, delivery creation, and post-commit
     * notification pipeline as WebSocket chat handling.
     */
    @PostMapping("/send/message")
    public ResponseEntity<?> sendMessage(
            @RequestHeader("X-Conversation-Id") Long conversationId,
            @Valid @RequestBody MessageReqDto messageReqDto,
            Principal principal
    ) {
        if (principal == null || principal.getName() == null || principal.getName().isBlank()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("User is not authenticated");
        }
        if (conversationId == null || conversationId <= 0) {
            return ResponseEntity.badRequest().body("Conversation id is not valid");
        }
        if (messageReqDto == null || messageReqDto.getReceiver() == null || messageReqDto.getReceiver().isBlank()) {
            return ResponseEntity.badRequest().body("Message request is not valid");
        }

        String currentUserId = principal.getName();
        if (!conversationRepo.existsConversationForUser(conversationId, currentUserId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Conversation not found or not authorized");
        }
        Optional<String> expectedReceiver = conversationRepo.findReceiver(conversationId, currentUserId);
        if (expectedReceiver.isEmpty() || !expectedReceiver.get().equals(messageReqDto.getReceiver())) {
            return ResponseEntity.badRequest().body("Receiver does not belong to the specified conversation");
        }

        MessageResDto saved = chatSer.handleMessage(messageReqDto, currentUserId);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

//    Checked
    @PostMapping("/mark/delivered")
    public ResponseEntity<?> markAsDelivered(
            Principal principal
    ){
        String userId=principal.getName();
        if(userId==null || userId.isBlank() || userId.length()<3)return ResponseEntity.badRequest().body("UserId is not valid");
        return messageDeliverySer.markAsDelivered(userId);
    }

    @DeleteMapping("/{messageId}/delete-for-everyone")
    public ResponseEntity<?> deleteForEveryone(
            @PathVariable Long messageId
    ) {
        return messageSer.deleteFromEveryOne(messageId);
    }


    @PutMapping("/edit")
    public ResponseEntity<?> updateMessage(
            @Valid @RequestBody MessageEditReqDto reqDto
    ) {
        return messageSer.editMessage(reqDto);
    }
}
