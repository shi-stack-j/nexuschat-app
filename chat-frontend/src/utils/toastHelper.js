import toast from 'react-hot-toast';
import { getApiErrorMessage } from './apiError.js';

const ERROR_DEDUPE_WINDOW_MS = 1500;
const recentErrorToasts = new Map();

/**
 * Pure helper to suppress identical error toasts triggered within a short window
 * (e.g., when both a service/interceptor and a component catch the same error).
 */
export const shouldEmitErrorToast = (message, now = Date.now(), tracker = recentErrorToasts, windowMs = ERROR_DEDUPE_WINDOW_MS) => {
  if (!message) return false;

  // Prune expired entries so the map stays small
  for (const [key, timestamp] of tracker.entries()) {
    if (now - timestamp >= windowMs) {
      tracker.delete(key);
    }
  }

  const lastShown = tracker.get(message);
  if (lastShown !== undefined && now - lastShown < windowMs) {
    return false;
  }

  tracker.set(message, now);
  return true;
};

/**
 * TOAST HELPER
 * 
 * Why this helper exists:
 * - Standardizes the toast notification styling (colors, layout, icons) across the application.
 * - Isolates the react-hot-toast dependency. If we change library in the future, we only edit this file.
 * 
 * PLACEHOLDER FOR WEBSOCKETS & STOMP INTEGRATION:
 * The backend developer can trigger these functions directly inside the STOMP Client callbacks:
 * 
 *   // 1. Connection success callback
 *   stompClient.connect({}, () => {
 *      toastHelper.connection.connected(currentUserId);
 *   }, (err) => {
 *      toastHelper.connection.error(err.message);
 *   });
 * 
 *   // 2. On user presence subscription callback (e.g. '/topic/active')
 *   onPresenceEvent((userEvent) => {
 *      if (userEvent.type === 'JOIN') {
 *         toastHelper.user.connected(userEvent.userId);
 *      } else if (userEvent.type === 'LEAVE') {
 *         toastHelper.user.disconnected(userEvent.userId);
 *      }
 *   });
 * 
 *   // 3. On new message from inactive chat
 *   onMessageReceived((msg) => {
 *      if (msg.senderId !== selectedChatUserId) {
 *         toastHelper.chat.newMessage(msg.senderId, msg.content);
 *      }
 *   });
 */

const toastStyles = {
  style: {
    background: '#172033',
    color: '#f1f5f9',
    borderRadius: '12px',
    border: '1px solid #243044',
    boxShadow: '0 10px 24px -8px rgba(0, 0, 0, 0.35)',
    fontSize: '0.875rem',
    fontFamily: 'Inter, ui-sans-serif, system-ui, sans-serif',
  },
};

export const toastHelper = {
  success: (message) => {
    toast.success(message, {
      ...toastStyles,
      iconTheme: {
        primary: '#10b981', // Emerald-500
        secondary: '#1f2937',
      },
    });
  },

  error: (errorOrMessage, options = {}) => {
    const { fallback = 'Something went wrong. Please try again.', id, ...rest } = options;
    const message = typeof errorOrMessage === 'string'
      ? getApiErrorMessage(new Error(errorOrMessage), fallback)
      : getApiErrorMessage(errorOrMessage, fallback);

    if (!shouldEmitErrorToast(message)) {
      return undefined;
    }

    return toast.error(message, {
      ...toastStyles,
      ...(id ? { id } : {}),
      ...rest,
      iconTheme: {
        primary: '#ef4444', // Red-500
        secondary: '#1f2937',
      },
    });
  },

  info: (message) => {
    toast(message, {
      ...toastStyles,
      icon: 'ℹ️',
    });
  },

  // WebSocket / Connection status helpers
  connection: {
    connecting: () => {
      return toast.loading('Connecting to WebSocket server...', {
        ...toastStyles,
        id: 'ws-conn-status',
      });
    },
    dismiss: () => {
      toast.dismiss('ws-conn-status');
    },
    connected: (userId) => {
      toast.success(`Connected as ${userId}`, {
        ...toastStyles,
        id: 'ws-conn-status', // Hardcoded ID to replace existing connection loading state
        iconTheme: {
          primary: '#10b981',
          secondary: '#1f2937',
        },
      });
    },
    disconnected: () => {
      toast.error('Disconnected from server. Reconnecting...', {
        ...toastStyles,
        id: 'ws-conn-status',
        iconTheme: {
          primary: '#f59e0b', // Amber-500
          secondary: '#1f2937',
        },
      });
    },
    error: (errDetail) => {
      toast.error(`Connection lost: ${errDetail || 'Server unreachable'}`, {
        ...toastStyles,
        id: 'ws-conn-status',
      });
    },
  },

  // User presence notifications
  user: {
    connected: (userId) => {
      toast(`${userId} came online`, {
        ...toastStyles,
        icon: '🟢',
        duration: 3000,
      });
    },
    disconnected: (userId) => {
      toast(`${userId} went offline`, {
        ...toastStyles,
        icon: '🔴',
        duration: 3000,
      });
    },
  },

  // Incoming messages notifications
  chat: {
    newMessage: (senderId, content) => {
      const truncated = content.length > 30 ? `${content.substring(0, 30)}...` : content;
      toast(`New message from ${senderId}: "${truncated}"`, {
        ...toastStyles,
        icon: '💬',
        duration: 4000,
      });
    },
  },
};

export default toastHelper;
