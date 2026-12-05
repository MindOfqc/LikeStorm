package com.qc.likestorm;

import cn.hutool.core.util.RandomUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qc.likestorm.constant.UserConstant;
import com.qc.likestorm.model.entity.User;
import com.qc.likestorm.service.BlogService;
import com.qc.likestorm.service.ThumbService;
import com.qc.likestorm.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.Cookie;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.hamcrest.Matchers.containsString;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.verify;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ThumbBackendApplicationTests {

    @Resource
    private ThumbService thumbService;

    @Resource
    private UserService userService;

    @Resource
    private BlogService blogService;

    @Test
    void contextLoads() {
        assertThat(thumbService.count()).isGreaterThanOrEqualTo(0);
        assertThat(userService.count()).isGreaterThanOrEqualTo(0);
        assertThat(blogService.count()).isGreaterThanOrEqualTo(0);
    }

    @Test
    @EnabledIfSystemProperty(named = "likestorm.run-destructive-tests", matches = "true")
    void addUser() {
        for (int i = 0; i < 50000; i++) {
            User user = new User();
            user.setUsername(RandomUtil.randomString(6));
            userService.save(user);
        }
    }

    @Resource
    private MockMvc mockMvc;

    @Resource
    private JdbcTemplate db;

    @Resource
    private StringRedisTemplate redis;

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private SessionRepository<? extends Session> sessions;

    @MockitoBean
    private JavaMailSender mailSender;

    @Test
    void userIdCannotBeUsedAsLogin() throws Exception {
        mockMvc.perform(get("/user/login").param("userId", "1"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void anonymousEndpointsWorkAndAdminOverviewRequiresLogin() throws Exception {
        mockMvc.perform(get("/user/get/login"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/user/captcha"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.image").isNotEmpty());

        mockMvc.perform(get("/blog/list"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").isArray());

        mockMvc.perform(get("/admin/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40101));

        mockMvc.perform(put("/user/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40100));

        mockMvc.perform(get("/chat/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40100));
    }

    @Test
    void sliderImageIsEmbeddableAndRejectsMisalignedPiece() throws Exception {
        MvcResult imageResult = mockMvc.perform(get("/user/captcha"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andReturn();
        Cookie cookie = imageResult.getResponse().getCookie("SESSION");
        assertThat(cookie).isNotNull();

        String imageDataUrl = objectMapper.readTree(imageResult.getResponse().getContentAsString())
                .path("data").path("image").asText();
        String svgPrefix = "data:image/svg+xml;base64,";
        assertThat(imageDataUrl).startsWith(svgPrefix);
        String svg = new String(Base64.getDecoder().decode(imageDataUrl.substring(svgPrefix.length())), StandardCharsets.UTF_8);
        assertThat(svg).contains("<svg", "viewBox=", "<path");

        Session session = sessions.findById(cookieSessionId(cookie));
        assertThat(session).isNotNull();
        Integer target = session.getAttribute("captcha_target");
        assertThat(target).isBetween(20, 80);
        int wrongPosition = target <= 77 ? target + 3 : target - 3;
        mockMvc.perform(post("/user/captcha")
                        .cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"position\":" + wrongPosition + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40000));

        CaptchaChallenge retry = requestCaptcha(cookie);
        verifyCaptcha(retry);
    }

    @Test
    void reservedAdminNicknameCannotBeRegistered() throws Exception {
        String email = String.format("%011d@qq.com", 10_000_000_000L + System.currentTimeMillis() % 80_000_000_000L);
        mockMvc.perform(post("/user/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"username\":\"管理员\",\"password\":\"Test-Pass-2026!\",\"code\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40000))
                .andExpect(jsonPath("$.message").value("昵称“管理员”是系统保留名称，请换一个昵称"));
        assertThat(userService.lambdaQuery().eq(User::getEmail, email).one()).isNull();
    }

    @Test
    void registrationLoginAndLogoutCompleteWithoutSendingRealMail() throws Exception {
        String email = (10_000L + System.currentTimeMillis() % 89_999_999_999L) + "@qq.com";
        String password = "Test-Pass-2026!";
        Cookie sessionCookie = null;
        Long userId = null;

        try {
            CaptchaChallenge codeChallenge = requestCaptcha(null);
            sessionCookie = codeChallenge.cookie();
            verifyCaptcha(codeChallenge);
            mockMvc.perform(post("/user/send-code")
                            .cookie(sessionCookie)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            ArgumentCaptor<SimpleMailMessage> messageCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
            verify(mailSender).send(messageCaptor.capture());
            Matcher codeMatcher = Pattern.compile("\\b(\\d{6})\\b").matcher(messageCaptor.getValue().getText());
            assertThat(codeMatcher.find()).isTrue();
            String code = codeMatcher.group(1);

            mockMvc.perform(post("/user/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\",\"username\":\"注册测试\",\"password\":\"" + password + "\",\"code\":\"" + code + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            User registered = userService.lambdaQuery().eq(User::getEmail, email).one();
            assertThat(registered).isNotNull();
            userId = registered.getId();
            assertThat(registered.getPasswordHash()).isNotEqualTo(password);

            CaptchaChallenge loginChallenge = requestCaptcha(sessionCookie);
            sessionCookie = loginChallenge.cookie();
            verifyCaptcha(loginChallenge);
            MvcResult loginResult = mockMvc.perform(post("/user/login")
                            .cookie(sessionCookie)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.email").value(email))
                    .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                    .andReturn();

            Cookie rotatedCookie = loginResult.getResponse().getCookie("SESSION");
            if (rotatedCookie != null) sessionCookie = rotatedCookie;

            mockMvc.perform(get("/user/get/login").cookie(sessionCookie))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.email").value(email));

            mockMvc.perform(post("/user/logout").cookie(sessionCookie))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));
        } finally {
            if (userId != null) {
                db.update("DELETE FROM login_event WHERE userId = ?", userId);
                userService.removeById(userId);
            }
            redis.delete(List.of(
                    "auth:mail:ip:127.0.0.1",
                    "auth:mail:cooldown:" + email,
                    "auth:code:" + email,
                    "auth:code-attempt:" + email,
                    "auth:login:ip:127.0.0.1",
                    "auth:login:account:" + email
            ));
        }
    }

    @Test
    void authenticatedAdminCanLoadOverviewAndUserCannot() throws Exception {
        User user = new User();
        user.setUsername("access-control-test");
        user.setRole("USER");
        userService.save(user);
        CaptchaChallenge challenge = requestCaptcha(null);
        saveSessionAttribute(cookieSessionId(challenge.cookie()), UserConstant.LOGIN_USER, user);
        try {
            mockMvc.perform(get("/admin/overview").cookie(challenge.cookie()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(40101));

            user.setRole("ADMIN");
            userService.updateById(user);
            saveSessionAttribute(cookieSessionId(challenge.cookie()), UserConstant.LOGIN_USER, user);
            mockMvc.perform(get("/admin/overview").cookie(challenge.cookie()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.users").value(String.valueOf(userService.count())))
                    .andExpect(jsonPath("$.data.loginTrend.length()").value(14))
                    .andExpect(jsonPath("$.data.chatTrend.length()").value(14))
                    .andExpect(jsonPath("$.data.locations").isArray());
        } finally {
            db.update("DELETE FROM login_event WHERE userId = ?", user.getId());
            db.update("DELETE FROM chat_message WHERE userId = ?", user.getId());
            userService.removeById(user.getId());
        }
    }

    @Test
    void authenticatedUserCanUpdateProfileAndAvatar() throws Exception {
        User user = new User();
        user.setUsername("profile-before");
        user.setRole("USER");
        userService.save(user);
        CaptchaChallenge challenge = requestCaptcha(null);
        saveSessionAttribute(cookieSessionId(challenge.cookie()), UserConstant.LOGIN_USER, user);
        String avatar = tinyJpegDataUrl();
        try {
            mockMvc.perform(put("/user/profile")
                            .cookie(challenge.cookie())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"profile-after\",\"bio\":\"分享新的发现\",\"avatar\":\"" + avatar + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.username").value("profile-after"))
                    .andExpect(jsonPath("$.data.bio").value("分享新的发现"))
                    .andExpect(jsonPath("$.data.avatar").value(avatar));

            User updated = userService.getById(user.getId());
            assertThat(updated.getUsername()).isEqualTo("profile-after");
            assertThat(updated.getBio()).isEqualTo("分享新的发现");
            assertThat(updated.getAvatar()).isEqualTo(avatar);

            mockMvc.perform(put("/user/profile")
                            .cookie(challenge.cookie())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"should-not-save\",\"bio\":\"\",\"avatar\":\"data:image/jpeg;base64,not-a-jpeg\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(40000));
            assertThat(userService.getById(user.getId()).getUsername()).isEqualTo("profile-after");

            mockMvc.perform(put("/user/profile")
                            .cookie(challenge.cookie())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"管理员\",\"bio\":\"\",\"avatar\":\"" + avatar + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(40000))
                    .andExpect(jsonPath("$.message").value("昵称“管理员”是系统保留名称，请换一个昵称"));
            assertThat(userService.getById(user.getId()).getUsername()).isEqualTo("profile-after");

            mockMvc.perform(get("/user/get/login").cookie(challenge.cookie()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.username").value("profile-after"))
                    .andExpect(jsonPath("$.data.avatar").value(avatar));
        } finally {
            userService.removeById(user.getId());
        }
    }

    @Test
    void existingAdminCanKeepItsReservedSystemNickname() throws Exception {
        User admin = new User();
        admin.setUsername("管理员");
        admin.setRole("ADMIN");
        userService.save(admin);
        CaptchaChallenge challenge = requestCaptcha(null);
        saveSessionAttribute(cookieSessionId(challenge.cookie()), UserConstant.LOGIN_USER, admin);
        try {
            mockMvc.perform(put("/user/profile")
                            .cookie(challenge.cookie())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"管理员\",\"bio\":\"系统管理员\",\"avatar\":\"\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.username").value("管理员"))
                    .andExpect(jsonPath("$.data.bio").value("系统管理员"));
        } finally {
            userService.removeById(admin.getId());
        }
    }

    @Test
    void authenticatedUserCanLoadOnlyTheLatestFiftyChatMessagesInOrder() throws Exception {
        User user = new User();
        user.setUsername("history-test-user");
        user.setRole("USER");
        userService.save(user);
        CaptchaChallenge challenge = requestCaptcha(null);
        saveSessionAttribute(cookieSessionId(challenge.cookie()), UserConstant.LOGIN_USER, user);
        try {
            for (int i = 0; i < 52; i++) {
                db.update("INSERT INTO chat_message (userId, content) VALUES (?, ?)", user.getId(), "history-" + String.format("%02d", i));
            }

            mockMvc.perform(get("/chat/history").cookie(challenge.cookie()))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", containsString("no-store")))
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.length()").value(50))
                    .andExpect(jsonPath("$.data[0].username").value("history-test-user"))
                    .andExpect(jsonPath("$.data[0].role").value("USER"))
                    .andExpect(jsonPath("$.data[0].content").value("history-02"))
                    .andExpect(jsonPath("$.data[49].content").value("history-51"));
        } finally {
            db.update("DELETE FROM chat_message WHERE userId = ?", user.getId());
            userService.removeById(user.getId());
        }
    }

    private CaptchaChallenge requestCaptcha(Cookie existingCookie) throws Exception {
        var request = get("/user/captcha");
        if (existingCookie != null) request.cookie(existingCookie);
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Cookie cookie = result.getResponse().getCookie("SESSION");
        if (cookie == null) cookie = existingCookie;
        assertThat(cookie).isNotNull();
        Session session = sessions.findById(cookieSessionId(cookie));
        assertThat(session).isNotNull();
        Integer position = (Integer) session.getAttribute("captcha_target");
        assertThat(position).isBetween(20, 80);
        return new CaptchaChallenge(cookie, position);
    }

    private void verifyCaptcha(CaptchaChallenge challenge) throws Exception {
        mockMvc.perform(post("/user/captcha")
                        .cookie(challenge.cookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"position\":" + challenge.position() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    private void saveSessionAttribute(String sessionId, String name, Object value) {
        saveSessionAttribute(sessions, sessionId, name, value);
    }

    private static <S extends Session> void saveSessionAttribute(
            SessionRepository<S> repository, String sessionId, String name, Object value) {
        S session = repository.findById(sessionId);
        assertThat(session).isNotNull();
        session.setAttribute(name, value);
        repository.save(session);
    }

    private static String cookieSessionId(Cookie cookie) {
        return new String(Base64.getUrlDecoder().decode(cookie.getValue()), StandardCharsets.UTF_8);
    }

    private static String tinyJpegDataUrl() throws Exception {
        BufferedImage image = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        assertThat(ImageIO.write(image, "jpeg", bytes)).isTrue();
        return "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    private record CaptchaChallenge(Cookie cookie, Integer position) {
    }


}
