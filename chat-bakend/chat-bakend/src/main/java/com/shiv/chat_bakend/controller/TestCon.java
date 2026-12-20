package com.shiv.chat_bakend.controller;

import com.shiv.chat_bakend.repository.ConversationRepo;
import com.shiv.chat_bakend.repository.MessageDeliveryRepo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.security.Principal;

@Controller
@RequestMapping("/test")
public class TestCon {
    @Autowired
    private MessageDeliveryRepo messageDeliveryRepo;
    @Autowired
    private ConversationRepo conversationRepo;

    @GetMapping("/count")
    public ResponseEntity<?> getCount(
            @RequestParam("cId") Long cId,
            @RequestParam(value = "uId", required = false) String uId,
            Principal principal
    ) {
        if (principal == null || principal.getName() == null || principal.getName().isBlank()) {
            throw new AccessDeniedException("Authentication is required.");
        }
        String currentUserId = principal.getName();
        if (uId != null && !uId.isBlank() && !currentUserId.equals(uId.trim())) {
            throw new AccessDeniedException("You do not have permission to access another user's unread count.");
        }
        if (cId == null || cId <= 0) {
            return ResponseEntity.badRequest().body("Conversation id is not valid");
        }
        if (!conversationRepo.existsConversationForUser(cId, currentUserId)) {
            throw new AccessDeniedException("You do not have permission to access this conversation.");
        }
        long count = messageDeliveryRepo.countUnreadMessagesByConversation(currentUserId, cId, null);
        return ResponseEntity.ok(count);
    }
}
