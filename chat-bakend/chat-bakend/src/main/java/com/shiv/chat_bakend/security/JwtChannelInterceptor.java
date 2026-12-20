package com.shiv.chat_bakend.security;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.Set;

//This is the channel interceptor class it is used to intercept every incoming request of the websocket from client to server
@Component
public class JwtChannelInterceptor implements ChannelInterceptor {

    private static final Set<String> ALLOWED_USER_SUBSCRIPTIONS = Set.of(
            "/user/queue/messages",
            "/user/queue/notifications",
            "/user/queue/notification"
    );

    @Autowired
    private JwtService jwtSer;
    @Autowired
    private CustomUserDetailsService customUserDetailsService;

    @Override
    public @Nullable Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accesor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accesor == null) return message;

        StompCommand command = accesor.getCommand();
        if (StompCommand.CONNECT.equals(command)) {
            String authHeader = accesor.getFirstNativeHeader("Authorization");
            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                throw new AccessDeniedException("Authorization header missing");
            }
            String jwt = authHeader.substring(7);
            String username = jwtSer.extractUserName(jwt);
            CustomUserDetails userDetails = (CustomUserDetails) customUserDetailsService.loadUserByUsername(username);
            if (!jwtSer.validateToken(jwt, userDetails)) {
                throw new AccessDeniedException("Invalid JWT Token");
            }
            System.out.println("WebSocket JWT authentication succeeded for user: " + username);
            Authentication authentication = new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
            accesor.setUser(authentication);
        } else if (StompCommand.SUBSCRIBE.equals(command)) {
            Principal user = accesor.getUser();
            if (user == null || user.getName() == null || user.getName().isBlank()) {
                throw new AccessDeniedException("WebSocket authentication is required to subscribe.");
            }
            String destination = accesor.getDestination();
            if (!isAllowedSubscription(destination)) {
                throw new AccessDeniedException("Subscription to this destination is not permitted.");
            }
        } else if (StompCommand.SEND.equals(command)) {
            Principal user = accesor.getUser();
            if (user == null || user.getName() == null || user.getName().isBlank()) {
                throw new AccessDeniedException("WebSocket authentication is required to send messages.");
            }
        }
        return message;
    }

    public static boolean isAllowedSubscription(String destination) {
        if (destination == null || destination.isBlank()) {
            return false;
        }
        return ALLOWED_USER_SUBSCRIPTIONS.contains(destination.trim());
    }
}
