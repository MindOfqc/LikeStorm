package com.qc.likestorm;

import com.qc.likestorm.constant.UserConstant;
import com.qc.likestorm.model.entity.User;
import com.qc.likestorm.service.UserService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "likestorm.pulsar.listeners-enabled=false")
@ActiveProfiles("test")
class ChatWebSocketIntegrationTest {
    @LocalServerPort
    private int port;

    @Resource
    private SessionRepository<? extends Session> sessions;

    @Resource
    private UserService userService;

    @Resource
    private JdbcTemplate db;

    @Test
    void authenticatedSessionCanSendAndReceiveChatMessage() throws Exception {
        User user = new User();
        user.setUsername("websocket-test-user");
        user.setRole("USER");
        userService.save(user);

        Session session = createLoginSession(user);
        String sessionId = session.getId();
        String cookieValue = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(sessionId.getBytes(StandardCharsets.UTF_8));
        String content = "websocket-e2e-" + System.currentTimeMillis();
        CountDownLatch received = new CountDownLatch(1);
        AtomicReference<String> receivedPayload = new AtomicReference<>();
        TextWebSocketHandler handler = new TextWebSocketHandler() {
            @Override
            protected void handleTextMessage(WebSocketSession socket, TextMessage message) {
                receivedPayload.set(message.getPayload());
                received.countDown();
            }
        };
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.add(HttpHeaders.COOKIE, "SESSION=" + cookieValue);
        URI endpoint = URI.create("ws://127.0.0.1:" + port + "/api/ws/chat");
        WebSocketSession socket = null;

        try {
            socket = new StandardWebSocketClient().execute(handler, headers, endpoint)
                    .get(10, TimeUnit.SECONDS);
            assertThat(socket.isOpen()).isTrue();
            socket.sendMessage(new TextMessage(content));
            assertThat(received.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(receivedPayload.get())
                    .contains("\"username\":\"websocket-test-user\"")
                    .contains("\"role\":\"USER\"")
                    .contains(content);
            assertThat(db.queryForObject(
                    "SELECT COUNT(*) FROM chat_message WHERE userId = ? AND content = ?",
                    Integer.class, user.getId(), content)).isEqualTo(1);
        } finally {
            if (socket != null && socket.isOpen()) socket.close();
            db.update("DELETE FROM chat_message WHERE userId = ?", user.getId());
            userService.removeById(user.getId());
            sessions.deleteById(sessionId);
        }
    }

    private Session createLoginSession(User user) {
        return createLoginSession(sessions, user);
    }

    private static <S extends Session> S createLoginSession(SessionRepository<S> repository, User user) {
        S session = repository.createSession();
        session.setAttribute(UserConstant.LOGIN_USER, user);
        repository.save(session);
        return session;
    }
}
