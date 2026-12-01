package com.qc.likestorm.controller;

import com.qc.likestorm.common.BaseResponse;
import com.qc.likestorm.common.ErrorCode;
import com.qc.likestorm.common.ResultUtils;
import com.qc.likestorm.model.entity.User;
import com.qc.likestorm.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;

@RestController
@RequestMapping("admin")
public class AdminController {
    private final UserService users;
    private final JdbcTemplate db;

    public AdminController(UserService users, JdbcTemplate db) {
        this.users = users;
        this.db = db;
    }

    @GetMapping("/overview")
    public BaseResponse<?> overview(HttpServletRequest request) {
        User user = users.getLoginUser(request);
        if (user == null || !"ADMIN".equals(user.getRole())) return ResultUtils.error(ErrorCode.NO_AUTH_ERROR);
        User currentUser = users.getById(user.getId());
        if (currentUser == null || !"ADMIN".equals(currentUser.getRole())) return ResultUtils.error(ErrorCode.NO_AUTH_ERROR);
        return ResultUtils.success(Map.of(
            "users", db.queryForObject("SELECT COUNT(*) FROM user", Long.class),
            "logins", db.queryForObject("SELECT COUNT(*) FROM login_event", Long.class),
            "today", db.queryForObject("SELECT COUNT(*) FROM login_event WHERE createdAt >= CURRENT_DATE", Long.class),
            "messages", db.queryForObject("SELECT COUNT(*) FROM chat_message", Long.class),
            "events", db.queryForList("SELECT u.username, u.email, e.ip, e.location, e.createdAt FROM login_event e JOIN user u ON u.id=e.userId ORDER BY e.id DESC LIMIT 100")
        ));
    }
}
