import { Client } from '@stomp/stompjs';
import SockJS from 'sockjs-client';

/**
 * CHAT SERVICE
 * 
 * Centralized client managing the WebSocket STOMP protocol lifecycle.
 * Features auto-reconnect (reconnectDelay: 5000) and prevents duplicate subscriptions.
 */
class ChatService {
  client = null;
  activeSubscriptions = {};

  connect(token, onConnect, onDisconnect) {
    if (this.client && (this.client.active || this.client.connected)) {
      return;
    }

    this.client = new Client({
      webSocketFactory: () => new SockJS(import.meta.env.VITE_WS_URL || 'http://localhost:8080/chat-app/v1/ws-sockjs'),
      reconnectDelay: 5000,

      connectHeaders: {
        Authorization: 'Bearer ' + token
      },

      onConnect: () => {
        if (onConnect) {
          onConnect();
        }
      },

      onDisconnect: () => {
        if (onDisconnect) onDisconnect();
      },

      onStompError: () => {
        console.error('STOMP protocol error occurred.');
      }
    });
    this.client.activate();
  }

  sendMessage(message) {
    if (!this.client || !this.client.connected) {
      throw new Error('STOMP client is not connected.');
    }

    // Map frontend message model to backend MessageReqDto
    const chatMessage = {
      receiver: message.receiverId, // maps to backend expected receiver (min=3 size validation)
      content: message.content,
      tempMessageId: message.tempMessageId || message.id, // unique temporary message ID
      sendAt: message.timestamp // Maps ISO 8601 timestamp string
    };

    this.client.publish({
      destination: '/app/chat',
      body: JSON.stringify(chatMessage)
    });
  }

  subscribeToMessages(destination, onMessageReceived) {
    if (!this.client || !this.client.connected) {
      throw new Error('STOMP client is not connected to subscribe.');
    }

    // Unsubscribe from any previous subscription on this destination to prevent duplicate listeners
    if (this.activeSubscriptions[destination]) {
      try {
        this.activeSubscriptions[destination].unsubscribe();
      } catch (err) {
        console.error('Failed to unsubscribe previous subscription:', err);
      }
    }

    const subscription = this.client.subscribe(destination, onMessageReceived);
    this.activeSubscriptions[destination] = subscription;
    return subscription;
  }

  sendTypingStatus(conversationId, isTyping) {
    if (!this.client || !this.client.connected) return;
    this.client.publish({
      destination: '/app/chat.typingAck',
      body: JSON.stringify({
        conversationId,
        isTyping: isTyping
      })
    });
  }

  sendReadAck(conversationId) {
    if (!this.client || !this.client.connected) return;
    this.client.publish({
      destination: '/app/chat.readAck',
      body: JSON.stringify({
        conversationId
      })
    });
  }

  sendDeliveryAck(messageId) {
    if (!this.client || !this.client.connected) return;
    this.client.publish({
      destination: '/app/chat.deliveryAck',
      body: JSON.stringify({
        messageId: Number(messageId)
      })
    });
  }

  disconnect() {
    if (this.client) {
      this.client.deactivate();
      this.client = null;
    }
    this.activeSubscriptions = {};
  }
}

const chatService = new ChatService();
export default chatService;
