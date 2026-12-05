package com.qc.likestorm.controller;

import com.qc.likestorm.common.BaseResponse;
import com.qc.likestorm.common.ErrorCode;
import com.qc.likestorm.common.ResultUtils;
import com.qc.likestorm.constant.UserConstant;
import com.qc.likestorm.model.entity.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.Timestamp;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@RestController
@RequestMapping("/chat")
public class ChatController {
    private static final int HISTORY_LIMIT = 50;
    private final JdbcTemplate db;

    public ChatController(JdbcTemplate db) {
        this.db = db;
    }

    @GetMapping("/history")
    public BaseResponse<?> history(HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        HttpSession session = request.getSession(false);
        if (session == null || !(session.getAttribute(UserConstant.LOGIN_USER) instanceof User)) {
            return ResultUtils.error(ErrorCode.NOT_LOGIN_ERROR);
        }

        List<Map<String, Object>> messages = db.query("""
                        SELECT m.id, u.username, COALESCE(u.avatar, '') AS avatar, u.role, m.content, m.createdAt
                        FROM chat_message m
                        JOIN user u ON u.id = m.userId
                        ORDER BY m.id DESC
                        LIMIT %d
                        """.formatted(HISTORY_LIMIT),
                (resultSet, rowNumber) -> {
                    Timestamp createdAt = resultSet.getTimestamp("createdAt");
                    return Map.of(
                            "id", resultSet.getLong("id"),
                            "username", Objects.toString(resultSet.getString("username"), "用户"),
                            "avatar", Objects.toString(resultSet.getString("avatar"), ""),
                            "role", Objects.toString(resultSet.getString("role"), "USER"),
                            "content", resultSet.getString("content"),
                            "createdAt", createdAt == null ? "" : createdAt.toInstant().toString());
                });
        Collections.reverse(messages);
        return ResultUtils.success(messages);
    }
}
