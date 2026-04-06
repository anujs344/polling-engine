package com.polling.engine.websocket;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.net.URI;

@Component
@RequiredArgsConstructor
@Slf4j
public class PollResultsWebSocketHandler extends TextWebSocketHandler {

    private final PollResultsBroadcastService broadcastService;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        String pollCode = extractPollCode(session);
        if (pollCode != null) {
            broadcastService.registerSession(pollCode, session);
        } else {
            log.warn("WebSocket connection without poll code, closing session={}", session.getId());
            try {
                session.close(CloseStatus.BAD_DATA);
            } catch (Exception e) {
                log.error("Error closing session", e);
            }
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String pollCode = extractPollCode(session);
        if (pollCode != null) {
            broadcastService.removeSession(pollCode, session);
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        // Clients don't send messages in this protocol; this is a push-only channel.
        // We could handle ping/pong or subscription changes here if needed.
        log.debug("Received message from client session={}: {}", session.getId(), message.getPayload());
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.error("WebSocket transport error for session={}", session.getId(), exception);
        String pollCode = extractPollCode(session);
        if (pollCode != null) {
            broadcastService.removeSession(pollCode, session);
        }
    }

    private String extractPollCode(WebSocketSession session) {
        URI uri = session.getUri();
        if (uri == null) return null;

        String path = uri.getPath();
        // Expected path: /ws/polls/{code}/results
        String[] parts = path.split("/");
        // parts: ["", "ws", "polls", "{code}", "results"]
        if (parts.length >= 4 && "ws".equals(parts[1]) && "polls".equals(parts[2])) {
            return parts[3];
        }
        return null;
    }
}
