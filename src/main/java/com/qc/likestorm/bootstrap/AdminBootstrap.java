package com.qc.likestorm.bootstrap;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Component
public class AdminBootstrap implements ApplicationRunner {
    private final Environment env;
    private final JdbcTemplate db;

    public AdminBootstrap(Environment env, JdbcTemplate db) {
        this.env = env;
        this.db = db;
    }

    @Override
    public void run(ApplicationArguments args) {
        String email = env.getProperty("LIKESTORM_ADMIN_EMAIL", "").trim().toLowerCase(Locale.ROOT);
        String password = env.getProperty("LIKESTORM_ADMIN_PASSWORD", "");
        if (email.isEmpty() && password.isEmpty()) return;
        if (!email.matches("^[1-9][0-9]{4,10}@qq\\.com$") || password.length() < 8 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("管理员邮箱或密码配置无效");
        }
        Integer existing = db.queryForObject("SELECT COUNT(*) FROM user WHERE email = ?", Integer.class, email);
        if (existing != null && existing == 0) {
            db.update("INSERT INTO user (username, email, passwordHash, role) VALUES (?, ?, ?, ?)",
                    "管理员", email, new BCryptPasswordEncoder().encode(password), "ADMIN");
        }
    }
}
