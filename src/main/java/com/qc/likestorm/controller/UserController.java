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
import java.text.Normalizer;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

@RestController
@RequestMapping("user")
public class UserController {
    private static final Pattern QQ_EMAIL = Pattern.compile("^[1-9][0-9]{4,10}@qq\\.com$");
    private static final String RESERVED_USERNAME_MESSAGE = "昵称“管理员”是系统保留名称，请换一个昵称";
    private static final String AVATAR_PREFIX = "data:image/jpeg;base64,";
    private static final int MAX_AVATAR_DATA_URL_LENGTH = 32 * 1024;
    private static final int MAX_AVATAR_BYTES = 24 * 1024;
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
        int puzzleLeft = target * 3 - 12;
        String svg = createCaptchaSvg(puzzleLeft);
        return ResultUtils.success(Map.of("image", "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8))));
    }

    private String createCaptchaSvg(int puzzleLeft) {
        int sunX = 35 + random.nextInt(231);
        int cloudX = 18 + random.nextInt(205);
        String puzzlePath = "M" + puzzleLeft + " 33 H" + (puzzleLeft + 7) + " C" + (puzzleLeft + 4) + " 23 " + (puzzleLeft + 20) + " 23 " + (puzzleLeft + 17) + " 33 H" + (puzzleLeft + 22) + " Q" + (puzzleLeft + 24) + " 33 " + (puzzleLeft + 24) + " 35 V37 C" + (puzzleLeft + 14) + " 35 " + (puzzleLeft + 14) + " 47 " + (puzzleLeft + 24) + " 45 V55 Q" + (puzzleLeft + 24) + " 57 " + (puzzleLeft + 22) + " 57 H" + puzzleLeft + " Z";
        return """
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 300 80" preserveAspectRatio="none">
                  <defs>
                    <linearGradient id="sky" x1="0" y1="0" x2="1" y2="1">
                      <stop offset="0" stop-color="#fff0dc"/>
                      <stop offset="0.55" stop-color="#ffe5d7"/>
                      <stop offset="1" stop-color="#d8eddf"/>
                    </linearGradient>
                    <pattern id="grain" width="14" height="14" patternUnits="userSpaceOnUse">
                      <circle cx="2" cy="3" r="0.8" fill="#765d4b" opacity="0.13"/>
                      <circle cx="10" cy="9" r="0.6" fill="#765d4b" opacity="0.1"/>
                    </pattern>
                  </defs>
                  <rect width="300" height="80" fill="url(#sky)"/>
                  <circle cx="%d" cy="17" r="14" fill="#ffe098"/>
                  <circle cx="%d" cy="17" r="19" fill="none" stroke="#fffdf7" stroke-width="2" opacity="0.7"/>
                  <path d="M%d 25 c1-5 9-6 12-2 c3-7 14-5 15 2 h5 c6 0 6 10-1 10 h-31 c-7 0-7-10 0-10z" fill="#fffdf7" opacity="0.84"/>
                  <path d="M0 47 C36 32 63 37 96 48 S153 39 186 44 S256 37 300 45 V80 H0 Z" fill="#c1dfc8"/>
                  <path d="M0 57 C39 47 72 53 109 59 S172 48 211 56 S265 50 300 55 V80 H0 Z" fill="#91bd9b"/>
                  <path d="M0 68 C49 58 83 67 126 70 S196 59 231 67 S276 62 300 65 V80 H0 Z" fill="#6f9d7b"/>
                  <path d="M14 52 l3-5 3 5 5 2-5 2-3 5-3-5-5-2z M257 31 l2-4 2 4 4 2-4 2-2 4-2-4-4-2z" fill="#fffdf7" opacity="0.88"/>
                  <path d="M37 69 q8-4 16 0 M229 72 q9-5 18 0" fill="none" stroke="#fffdf7" stroke-width="1.5" stroke-linecap="round" opacity="0.6"/>
                  <rect width="300" height="80" fill="url(#grain)"/>
                  <path d="%s" transform="translate(0 1)" fill="#292721" opacity="0.12"/>
                  <path d="%s" fill="#fffdf7" fill-opacity="0.97" stroke="#292721" stroke-width="1.8" stroke-dasharray="3 2" stroke-linejoin="round"/>
                </svg>
                """.formatted(sunX, sunX, cloudX, puzzlePath, puzzlePath);
    }

    @PostMapping("/captcha")
    public BaseResponse<?> verifyCaptcha(@RequestBody(required = false) Map<String, Integer> input, HttpServletRequest request) {
        HttpSession session = request.getSession();
        Integer expected = (Integer) session.getAttribute("captcha_target");
        Long time = (Long) session.getAttribute("captcha_time");
        Integer submitted = input == null ? null : input.get("position");
        session.removeAttribute("captcha_target");
        long age = time == null ? Long.MAX_VALUE : System.currentTimeMillis() - time;
        if (expected == null || submitted == null || age < 0 || age > 120000 ||
                Math.abs(expected - submitted) > 2) {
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

    private boolean isReservedUsername(String username) {
        return username != null && "管理员".equals(Normalizer.normalize(username.strip(), Normalizer.Form.NFKC));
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
        String username = Objects.toString(input.get("username"), "").strip();
        if (!QQ_EMAIL.matcher(email).matches() || password.length() < 8 || password.getBytes(StandardCharsets.UTF_8).length > 72 ||
                username.isEmpty() || username.length() > 30 || !code.matches("\\d{6}")) {
            return ResultUtils.error(ErrorCode.PARAMS_ERROR, "请检查昵称、邮箱、验证码及密码长度");
        }
        if (isReservedUsername(username)) return ResultUtils.error(ErrorCode.PARAMS_ERROR, RESERVED_USERNAME_MESSAGE);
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

    @PutMapping("/profile")
    public BaseResponse<?> updateProfile(@RequestBody Map<String, String> input, HttpServletRequest request) {
        User loggedIn = users.getLoginUser(request);
        if (loggedIn == null) return ResultUtils.error(ErrorCode.NOT_LOGIN_ERROR);
        User user = users.getById(loggedIn.getId());
        if (user == null) return ResultUtils.error(ErrorCode.NOT_LOGIN_ERROR);

        String username = Objects.toString(input.get("username"), "").strip();
        String bio = Objects.toString(input.get("bio"), "").strip();
        String avatar = input.containsKey("avatar") ? Objects.toString(input.get("avatar"), "") : Objects.toString(user.getAvatar(), "");
        if (username.isEmpty() || username.length() > 30 || bio.length() > 80) {
            return ResultUtils.error(ErrorCode.PARAMS_ERROR, "昵称需为 1–30 个字符，签名最多 80 个字符");
        }
        boolean keepingExistingAdminName = "ADMIN".equals(user.getRole()) && isReservedUsername(user.getUsername())
                && username.equals(user.getUsername().strip());
        if (isReservedUsername(username) && !keepingExistingAdminName) {
            return ResultUtils.error(ErrorCode.PARAMS_ERROR, RESERVED_USERNAME_MESSAGE);
        }
        if (!avatar.isEmpty() && !isValidAvatar(avatar)) {
            return ResultUtils.error(ErrorCode.PARAMS_ERROR, "头像图片无效或压缩后仍然过大");
        }

        user.setUsername(username);
        user.setBio(bio);
        user.setAvatar(avatar);
        if (!users.updateById(user)) return ResultUtils.error(ErrorCode.OPERATION_ERROR, "资料保存失败，请重试");
        request.getSession().setAttribute(UserConstant.LOGIN_USER, user);
        return ResultUtils.success(user);
    }

    private boolean isValidAvatar(String avatar) {
        if (!avatar.startsWith(AVATAR_PREFIX) || avatar.length() > MAX_AVATAR_DATA_URL_LENGTH) return false;
        try {
            byte[] bytes = Base64.getDecoder().decode(avatar.substring(AVATAR_PREFIX.length()));
            if (bytes.length == 0 || bytes.length > MAX_AVATAR_BYTES) return false;
            try (ImageInputStream imageInput = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
                if (imageInput == null) return false;
                Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
                if (!readers.hasNext()) return false;
                ImageReader reader = readers.next();
                try {
                    reader.setInput(imageInput, true, true);
                    if (!"JPEG".equalsIgnoreCase(reader.getFormatName())) return false;
                    int width = reader.getWidth(0);
                    int height = reader.getHeight(0);
                    return width > 0 && height > 0 && width <= 512 && height <= 512 && reader.read(0) != null;
                } finally {
                    reader.dispose();
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            return false;
        }
    }

    @PostMapping("/logout")
    public BaseResponse<?> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
        return ResultUtils.success(true);
    }
}
