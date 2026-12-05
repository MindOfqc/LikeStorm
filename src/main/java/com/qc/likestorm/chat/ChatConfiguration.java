package com.qc.likestorm.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qc.likestorm.constant.UserConstant;
import com.qc.likestorm.model.entity.User;
import jakarta.servlet.http.HttpSession;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Configuration
@EnableWebSocket
public class ChatConfiguration implements WebSocketConfigurer {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final SessionRepository<? extends Session> sessionRepository;
    private final Set<WebSocketSession> sessions = ConcurrentHashMap.newKeySet();

    public ChatConfiguration(JdbcTemplate db, ObjectMapper json, SessionRepository<? extends Session> sessionRepository) {
        this.db = db;
        this.json = json;
        this.sessionRepository = sessionRepository;
    }

    private boolean isActive(WebSocketSession socket) {
        String id = (String) socket.getAttributes().get("sessionId");
        Session session = id == null ? null : sessionRepository.findById(id);
        return session != null && session.getAttribute(UserConstant.LOGIN_USER) != null;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(new TextWebSocketHandler() {
            @Override public void afterConnectionEstablished(WebSocketSession session) {
                sessions.add(session);
            }
            @Override protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
                User user = (User) session.getAttributes().get("user");
                if (!isActive(session)) {
                    session.close(CloseStatus.POLICY_VIOLATION);
                    return;
                }
                String content = message.getPayload().trim();
                if (content.isEmpty() || content.length() > 1000) return;
                db.update("INSERT INTO chat_message (userId, content) VALUES (?, ?)", user.getId(), content);
                String payload = json.writeValueAsString(Map.of(
                        "username", user.getUsername(),
                        "avatar", user.getAvatar() == null ? "" : user.getAvatar(),
                        "role", user.getRole(),
                        "content", content));
                for (WebSocketSession target : sessions) {
                    try {
                        synchronized (target) {
                            if (target.isOpen() && isActive(target)) target.sendMessage(new TextMessage(payload));
                            else if (target.isOpen()) target.close(CloseStatus.POLICY_VIOLATION);
                        }
                    } catch (Exception ignored) {
                        sessions.remove(target);
                    }
                }
            }
            @Override public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
                sessions.remove(session);
            }
        }, "/ws/chat").addInterceptors(new HandshakeInterceptor() {
            @Override public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                                     WebSocketHandler handler, Map<String, Object> attributes) {
                if (!(request instanceof ServletServerHttpRequest servlet)) return false;
                HttpSession session = servlet.getServletRequest().getSession(false);
                if (session == null || !(session.getAttribute(UserConstant.LOGIN_USER) instanceof User user)) return false;
                attributes.put("user", user);
                attributes.put("sessionId", session.getId());
                return true;
            }
            @Override public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                                  WebSocketHandler handler, Exception exception) {}
        });
    }
}
