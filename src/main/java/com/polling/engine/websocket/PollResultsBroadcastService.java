package com.polling.engine.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.polling.engine.dto.WebSocketMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

@Service
@RequiredArgsConstructor
@Slf4j
public class PollResultsBroadcastService {

    private final ObjectMapper objectMapper;

    // Map of pollCode -> set of connected WebSocket sessions
    private final Map<String, Set<WebSocketSession>> pollSessions = new ConcurrentHashMap<>();

    public void registerSession(String pollCode, WebSocketSession session) {
        pollSessions.computeIfAbsent(pollCode, k -> new CopyOnWriteArraySet<>()).add(session);
        log.info("WebSocket session registered for poll={}, sessionId={}", pollCode, session.getId());
    }

    public void removeSession(String pollCode, WebSocketSession session) {
        Set<WebSocketSession> sessions = pollSessions.get(pollCode);
        if (sessions != null) {
            sessions.remove(session);
            if (sessions.isEmpty()) {
                pollSessions.remove(pollCode);
            }
        }
        log.info("WebSocket session removed for poll={}, sessionId={}", pollCode, session.getId());
    }

    /**
     * Broadcast vote update as a single atomic message to all connected clients.
     * The message includes delta changes so clients see the switch as one event.
     */
    public void broadcastVoteUpdate(String pollCode, List<WebSocketMessage.OptionChange> changes) {
        Set<WebSocketSession> sessions = pollSessions.get(pollCode);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }

        WebSocketMessage message = WebSocketMessage.builder()
                .type("VOTE_UPDATE")
                .pollCode(pollCode)
                .changes(changes)
                .totalVotes(changes.stream().mapToInt(WebSocketMessage.OptionChange::getDelta).sum())
                .timestamp(Instant.now())
                .build();

        try {
            String json = objectMapper.writeValueAsString(message);
            TextMessage textMessage = new TextMessage(json);

            for (WebSocketSession session : sessions) {
                if (session.isOpen()) {
                    try {
                        synchronized (session) {
                            session.sendMessage(textMessage);
                        }
                    } catch (IOException e) {
                        log.warn("Failed to send WebSocket message to session={}", session.getId(), e);
                        sessions.remove(session);
                    }
                } else {
                    sessions.remove(session);
                }
            }
        } catch (Exception e) {
            log.error("Failed to serialize WebSocket message for poll={}", pollCode, e);
        }
    }

    public int getActiveConnectionCount(String pollCode) {
        Set<WebSocketSession> sessions = pollSessions.get(pollCode);
        return sessions != null ? sessions.size() : 0;
    }
}
