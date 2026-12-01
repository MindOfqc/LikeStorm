package com.qc.likestorm.controller;

import com.qc.likestorm.common.BaseResponse;
import com.qc.likestorm.common.ErrorCode;
import com.qc.likestorm.common.ResultUtils;
import com.qc.likestorm.constant.UserConstant;
import com.qc.likestorm.model.entity.User;
import com.qc.likestorm.service.UserService;
import com.qc.likestorm.service.LoginLocationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.dao.DuplicateKeyException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

@RestController
@RequestMapping("user")
public class UserController {
    private static final Pattern QQ_EMAIL = Pattern.compile("^[1-9][0-9]{4,10}@qq\\.com$");
    private final UserService users;
    private final JdbcTemplate db;
    private final StringRedisTemplate redis;
    private final JavaMailSender mail;
    private final LoginLocationService locations;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final SecureRandom random = new SecureRandom();
    @Value("${spring.mail.username:}") private String sender;

    public UserController(UserService users, JdbcTemplate db, StringRedisTemplate redis, JavaMailSender mail, LoginLocationService locations) {
        this.users = users;
        this.db = db;
        this.redis = redis;
        this.mail = mail;
        this.locations = locations;
    }

    @GetMapping("/captcha")
    public BaseResponse<?> captcha(HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0");
        response.setHeader("Pragma", "no-cache");
        HttpSession session = request.getSession();
        int target = 20 + random.nextInt(61);
        session.setAttribute("captcha_target", target);
        session.setAttribute("captcha_time", System.currentTimeMillis());
        session.removeAttribute("captcha_passed");
        String svg = "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 300 80' preserveAspectRatio='none'><rect width='300' height='80' fill='#d8eddf'/><path d='M0 50 Q60 5 120 45 T240 35 T330 42' fill='none' stroke='#769b85' stroke-width='12'/><rect x='" + (target * 3 - 12) + "' y='23' width='24' height='34' rx='4' fill='#292721' stroke='white' stroke-width='2'/></svg>";
        return ResultUtils.success(Map.of("image", "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8))));
    }

    @PostMapping("/captcha")
    public BaseResponse<?> verifyCaptcha(@RequestBody Map<String, Integer> input, HttpServletRequest request) {
        HttpSession session = request.getSession();
        Integer expected = (Integer) session.getAttribute("captcha_target");
        Long time = (Long) session.getAttribute("captcha_time");
        session.removeAttribute("captcha_target");
        if (expected == null || time == null || System.currentTimeMillis() - time > 120000 ||
                Math.abs(expected - input.getOrDefault("position", -100)) > 2) {
            return ResultUtils.error(ErrorCode.PARAMS_ERROR, "验证未通过，请重试");
        }
        session.setAttribute("captcha_passed", System.currentTimeMillis());
        return ResultUtils.success(true);
    }

    private boolean consumeCaptcha(HttpSession session) {
        Long passed = (Long) session.getAttribute("captcha_passed");
        session.removeAttribute("captcha_passed");
        return passed != null && System.currentTimeMillis() - passed < 120000;
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private boolean limited(String key, int max, Duration ttl) {
        Long count = redis.opsForValue().increment(key);
        if (count != null && count == 1) redis.expire(key, ttl);
        return count != null && count > max;
    }

    @PostMapping("/send-code")
    public BaseResponse<?> sendCode(@RequestBody Map<String, String> input, HttpServletRequest request) {
        String email = normalize(input.get("email"));
        if (!QQ_EMAIL.matcher(email).matches()) return ResultUtils.error(ErrorCode.PARAMS_ERROR, "请输入有效的 QQ 邮箱");
        if (!consumeCaptcha(request.getSession())) return ResultUtils.error(ErrorCode.PARAMS_ERROR, "请先完成滑块验证");
        if (limited("auth:mail:ip:" + request.getRemoteAddr(), 20, Duration.ofHours(1)) ||
            !Boolean.TRUE.equals(redis.opsForValue().setIfAbsent("auth:mail:cooldown:" + email, "1", Duration.ofSeconds(60)))) {
            return ResultUtils.error(ErrorCode.OPERATION_ERROR, "发送过于频繁，请稍后再试");
        }
        if (sender.isBlank()) return ResultUtils.error(ErrorCode.OPERATION_ERROR, "邮箱服务未配置");
        String code = String.format("%06d", random.nextInt(1000000));
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(sender);
            message.setTo(email);
            message.setSubject("LikeStorm 注册验证码");
            message.setText("你的注册验证码为 " + code + "，10 分钟内有效。请勿转发。");
            mail.send(message);
            redis.opsForValue().set("auth:code:" + email, encoder.encode(code), Duration.ofMinutes(10));
            redis.delete("auth:code-attempt:" + email);
            return ResultUtils.success(true);
        } catch (Exception e) {
            redis.delete("auth:mail:cooldown:" + email);
            return ResultUtils.error(ErrorCode.OPERATION_ERROR, "验证码发送失败，请稍后重试");
        }
    }

    @PostMapping("/register")
    public BaseResponse<?> register(@RequestBody Map<String, String> input) {
        String email = normalize(input.get("email"));
        String password = Objects.toString(input.get("password"), "");
        String code = Objects.toString(input.get("code"), "");
        String username = Objects.toString(input.get("username"), "").trim();
        if (!QQ_EMAIL.matcher(email).matches() || password.length() < 8 || password.getBytes(StandardCharsets.UTF_8).length > 72 ||
                username.isEmpty() || username.length() > 30 || !code.matches("\\d{6}")) {
            return ResultUtils.error(ErrorCode.PARAMS_ERROR, "请检查昵称、邮箱、验证码及密码长度");
        }
        if (limited("auth:code-attempt:" + email, 8, Duration.ofMinutes(10))) return ResultUtils.error(ErrorCode.OPERATION_ERROR, "验证码尝试次数过多");
        String hash = redis.opsForValue().get("auth:code:" + email);
        if (hash == null || !encoder.matches(code, hash)) return ResultUtils.error(ErrorCode.PARAMS_ERROR, "验证码错误或已过期");
        if (!Boolean.TRUE.equals(redis.delete("auth:code:" + email))) return ResultUtils.error(ErrorCode.PARAMS_ERROR, "验证码已使用");
        User user = new User();
        user.setEmail(email);
        user.setUsername(username);
        user.setPasswordHash(encoder.encode(password));
        user.setRole("USER");
        try {
            users.save(user);
            return ResultUtils.success(true);
        } catch (DuplicateKeyException e) {
            return ResultUtils.error(ErrorCode.PARAMS_ERROR, "邮箱已注册");
        }
    }

    @PostMapping("/login")
    public BaseResponse<?> login(@RequestBody Map<String, String> input, HttpServletRequest request) {
        String email = normalize(input.get("email"));
        String password = Objects.toString(input.get("password"), "");
        if (!consumeCaptcha(request.getSession())) return ResultUtils.error(ErrorCode.PARAMS_ERROR, "请先完成滑块验证");
        if (limited("auth:login:ip:" + request.getRemoteAddr(), 50, Duration.ofMinutes(15)) ||
            limited("auth:login:account:" + email, 10, Duration.ofMinutes(15))) {
            return ResultUtils.error(ErrorCode.OPERATION_ERROR, "尝试次数过多，请稍后再试");
        }
        User user = users.lambdaQuery().eq(User::getEmail, email).one();
        if (user == null || user.getPasswordHash() == null || !encoder.matches(password, user.getPasswordHash())) {
            return ResultUtils.error(ErrorCode.PARAMS_ERROR, "账号或密码错误");
        }
        request.changeSessionId();
        request.getSession().setAttribute(UserConstant.LOGIN_USER, user);
        redis.delete("auth:login:account:" + email);
        db.update("INSERT INTO login_event (userId, ip, location) VALUES (?, ?, ?)", user.getId(), request.getRemoteAddr(), locations.locate(request.getRemoteAddr()));
        return ResultUtils.success(user);
    }

    @GetMapping("/get/login")
    public BaseResponse<?> current(HttpServletRequest request) {
        return ResultUtils.success(users.getLoginUser(request));
    }

    @PostMapping("/logout")
    public BaseResponse<?> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
        return ResultUtils.success(true);
    }
}
