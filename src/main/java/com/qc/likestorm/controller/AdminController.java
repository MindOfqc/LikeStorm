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
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

@RestController
@RequestMapping("admin")
public class AdminController {
    private static final int TREND_DAYS = 14;
    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final Set<String> TREND_TABLES = Set.of("login_event", "chat_message");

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
            "uniqueIps", db.queryForObject("SELECT COUNT(DISTINCT ip) FROM login_event", Long.class),
            "loginTrend", dailyCounts("login_event"),
            "chatTrend", dailyCounts("chat_message"),
            "locations", locationStats(),
            "events", db.queryForList("""
                    SELECT u.username, u.email, e.ip,
                           CASE
                               WHEN e.ip IN ('127.0.0.1', '::1', '0:0:0:0:0:0:0:1') THEN '本机'
                               WHEN e.location IS NULL OR TRIM(e.location) = '' OR e.location = '未知' THEN '待定位'
                               ELSE e.location
                           END AS location,
                           e.createdAt
                    FROM login_event e
                    JOIN user u ON u.id = e.userId
                    ORDER BY e.id DESC
                    LIMIT 100
                    """)
        ));
    }

    private List<Map<String, Object>> dailyCounts(String tableName) {
        if (!TREND_TABLES.contains(tableName)) throw new IllegalArgumentException("Unsupported trend table");
        Date todayValue = db.queryForObject("SELECT CURRENT_DATE", Date.class);
        LocalDate today = todayValue.toLocalDate();
        Timestamp start = Timestamp.valueOf(today.minusDays(TREND_DAYS - 1L).atStartOfDay());
        Timestamp end = Timestamp.valueOf(today.plusDays(1).atStartOfDay());
        Map<String, Long> countsByDay = new HashMap<>();
        String sql = "SELECT DATE(createdAt) AS day, COUNT(*) AS total "
                + "FROM " + tableName + " WHERE createdAt >= ? AND createdAt < ? "
                + "GROUP BY DATE(createdAt) ORDER BY DATE(createdAt)";
        for (Map<String, Object> row : db.queryForList(sql, start, end)) {
            countsByDay.put(row.get("day").toString(), ((Number) row.get("total")).longValue());
        }
        return IntStream.range(0, TREND_DAYS)
                .mapToObj(index -> {
                    String day = today.minusDays(TREND_DAYS - 1L - index).format(DAY_FORMAT);
                    return Map.<String, Object>of("day", day, "count", countsByDay.getOrDefault(day, 0L));
                })
                .toList();
    }

    private List<Map<String, Object>> locationStats() {
        return db.queryForList("""
                SELECT location, COUNT(*) AS count
                FROM (
                    SELECT CASE
                               WHEN ip IN ('127.0.0.1', '::1', '0:0:0:0:0:0:0:1') THEN '本机'
                               WHEN location IS NULL OR TRIM(location) = '' OR location = '未知' THEN '待定位'
                               ELSE location
                           END AS location
                    FROM login_event
                ) AS normalized_events
                GROUP BY location
                ORDER BY count DESC, location ASC
                LIMIT 10
                """);
    }
}
