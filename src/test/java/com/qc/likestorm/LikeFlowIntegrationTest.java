package com.qc.likestorm;

import com.qc.likestorm.constant.UserConstant;
import com.qc.likestorm.listener.thumb.ThumbConsumer;
import com.qc.likestorm.listener.thumb.msg.ThumbEvent;
import com.qc.likestorm.mapper.BlogMapper;
import com.qc.likestorm.model.dto.thumb.DoThumbRequest;
import com.qc.likestorm.model.entity.User;
import com.qc.likestorm.service.ThumbService;
import com.qc.likestorm.service.UserService;
import com.qc.likestorm.util.RedisKeyUtil;
import jakarta.annotation.Resource;
import org.apache.pulsar.client.api.Message;
import org.apache.pulsar.client.api.MessageId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.pulsar.core.PulsarTemplate;
import org.mockito.ArgumentCaptor;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "likestorm.pulsar.listeners-enabled=false")
@EnabledIfEnvironmentVariable(named = "LIKESTORM_DISPOSABLE_TEST_DATABASE", matches = "true")
class LikeFlowIntegrationTest {
    @Resource private JdbcTemplate db;
    @Resource private UserService users;
    @Resource(name = "thumbService") private ThumbService thumbs;
    @Resource private BlogMapper blogs;
    @Resource private RedisTemplate<String, Object> redis;
    @MockBean private PulsarTemplate<ThumbEvent> producer;

    @Test
    void likeAndUndoUpdateRedisAndPersistConsumedEvents() {
        User user = new User();
        user.setUsername("like test");
        user.setRole("USER");
        users.save(user);
        db.update("INSERT INTO blog (id, userId, title, content, thumbCount) VALUES (?, ?, ?, ?, ?)",
                99002L, user.getId(), "点赞测试", "测试内容", 0);
        String key = RedisKeyUtil.getUserThumbKey(user.getId());
        try {
            when(producer.sendAsync(eq("thumb-topic"), any(ThumbEvent.class)))
                    .thenReturn(CompletableFuture.completedFuture(MessageId.earliest));
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.getSession().setAttribute(UserConstant.LOGIN_USER, user);
            DoThumbRequest payload = new DoThumbRequest();
            payload.setBlogId(99002L);
            ThumbConsumer consumer = new ThumbConsumer(blogs, thumbs);

            assertThat(thumbs.doThumb(payload, request)).isTrue();
            assertThat(thumbs.hasThumb(99002L, user.getId())).isTrue();
            assertThatThrownBy(() -> thumbs.doThumb(payload, request)).hasMessageContaining("已点赞");
            ArgumentCaptor<ThumbEvent> events = ArgumentCaptor.forClass(ThumbEvent.class);
            verify(producer).sendAsync(eq("thumb-topic"), events.capture());
            @SuppressWarnings("unchecked") Message<ThumbEvent> message = mock(Message.class);
            when(message.getValue()).thenReturn(events.getValue());
            consumer.processBatch(List.of(message));
            assertThat(db.queryForObject("SELECT thumbCount FROM blog WHERE id = 99002", Integer.class)).isEqualTo(1);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM thumb WHERE userId = ? AND blogId = 99002", Integer.class, user.getId())).isEqualTo(1);

            assertThat(thumbs.undoThumb(payload, request)).isTrue();
            assertThat(thumbs.hasThumb(99002L, user.getId())).isFalse();
            assertThatThrownBy(() -> thumbs.undoThumb(payload, request)).hasMessageContaining("未点赞");
            verify(producer, times(2)).sendAsync(eq("thumb-topic"), events.capture());
            when(message.getValue()).thenReturn(events.getAllValues().get(events.getAllValues().size() - 1));
            consumer.processBatch(List.of(message));
            assertThat(db.queryForObject("SELECT thumbCount FROM blog WHERE id = 99002", Integer.class)).isZero();
            assertThat(db.queryForObject("SELECT COUNT(*) FROM thumb WHERE userId = ? AND blogId = 99002", Integer.class, user.getId())).isZero();
        } finally {
            redis.delete(key);
            db.update("DELETE FROM thumb WHERE userId = ? AND blogId = 99002", user.getId());
            db.update("DELETE FROM blog WHERE id = 99002");
            users.removeById(user.getId());
        }
    }
}
