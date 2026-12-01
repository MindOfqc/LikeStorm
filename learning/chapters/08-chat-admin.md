# 第 8 章：对话室和管理面板

## 本章目标

理解项目中两条不经过点赞队列的业务链路：登录用户聊天和管理员查看统计。

## 1. WebSocket 对话室

前端 `Chat.vue` 在用户登录状态变为 true 时连接 `/api/ws/chat`。页面发出的消息是普通文本；收到服务端数据后解析 JSON 并追加到本地消息列表。离开页面或退出登录会关闭连接。

服务端 `ChatConfiguration` 注册 `/ws/chat`，再由 `/api` Servlet 路径组成完整地址。握手拦截器要求请求已有 Session，且 Session 中包含登录用户；未登录的连接会被拒绝。

收到每条消息时，服务端重新检查 Session 是否仍有效，去除首尾空白，丢弃空消息和超过 1000 字符的内容。合法消息先写入 `chat_message`，再组成 username、role、content 的 JSON 广播给仍在线且 Session 有效的连接。

```mermaid
sequenceDiagram
    participant F as Chat.vue
    participant W as ChatConfiguration
    participant S as SessionRepository
    participant D as MySQL
    F->>W: 建立 /api/ws/chat
    W->>S: 校验登录 Session
    F->>W: 发送文本
    W->>S: 再检查 Session
    W->>D: 插入 chat_message
    W-->>F: 广播 JSON 给在线连接
```

连接集合保存在当前 JVM 的内存中。代码没有从数据库读取历史消息，也没有使用消息代理跨多台后端广播；重新进入页面时只会看到新收到的消息。这是理解本项目部署边界的重要线索。

## 2. 管理面板

前端只在 `currentUser.role === ADMIN` 时显示管理入口，但这只是界面控制。真正的权限在 `AdminController.overview`：它先检查 Session 用户角色，再重新从数据库读取该用户并再次确认角色，最后返回统计。

接口统计用户总数、登录总数、今日登录数、聊天消息数，并返回最近 100 条登录记录。页面通过 `/api/admin/overview` 获取这些数据，非管理员会看到错误提示。

## 3. 管理员初始化

`AdminBootstrap` 是 `ApplicationRunner`。启动时只有设置 `LIKESTORM_ADMIN_EMAIL` 和 `LIKESTORM_ADMIN_PASSWORD` 才尝试初始化；邮箱必须符合 QQ 邮箱规则，密码至少 8 个字符且最多 72 个 UTF-8 字节。如果该邮箱不存在，就插入 ADMIN 用户并保存 BCrypt 哈希。已存在的邮箱不会被覆盖或自动提升为管理员。

## 4. 登录地点

登录成功时，`UserController` 把来源地址交给 `LoginLocationService`。本机地址显示“本机”，内网/链路本地地址显示“内网”，公网地址请求 ipwho.is，失败则记录“未知”。

反向代理部署时，如果没有正确处理可信代理地址，应用可能只记录代理服务器 IP。公网地点查询也依赖外部服务和网络，因此不是本机确定性数据。

## 5. WebSocket 消息处理代码

握手阶段把 Session 中的 User 和 Session ID 放到 WebSocket 属性中；每次收到消息时，服务端重新查 Session 是否还有效：

```java
if (!isActive(session)) {
    session.close(CloseStatus.POLICY_VIOLATION);
    return;
}
String content = message.getPayload().trim();
if (content.isEmpty() || content.length() > 1000) return;
db.update("INSERT INTO chat_message (userId, content) VALUES (?, ?)",
        user.getId(), content);
```

顺序很重要：先检查登录，再校验内容，然后先保存数据库，最后才向在线连接广播。若广播失败，异常分支会从当前 JVM 的在线连接集合中移除该连接。聊天数据保存在 MySQL，但当前页面没有请求历史接口，因此数据库记录并不会自动显示成聊天历史。

## 6. 管理接口的权限不能只看前端

overview 方法的服务端校验是：

```java
User user = users.getLoginUser(request);
if (user == null || !"ADMIN".equals(user.getRole())) {
    return ResultUtils.error(ErrorCode.NO_AUTH_ERROR);
}
User currentUser = users.getById(user.getId());
if (currentUser == null || !"ADMIN".equals(currentUser.getRole())) {
    return ResultUtils.error(ErrorCode.NO_AUTH_ERROR);
}
```

第一个判断检查当前 Session 是否登录且带 ADMIN 角色；第二个判断按同一 userId 重新读数据库。即使旧 Session 仍保留 ADMIN 字段，数据库角色已经改变时，第二次检查也会拒绝访问。通过检查后，方法才执行 SQL 统计和返回最近登录记录。

Admin 页面可以根据 Pinia 角色隐藏入口，但用户仍能手动访问页面地址或直接请求 API。后端 overview 方法做两次判断：先看 Session 中的角色，再按用户 ID 从数据库重新读取角色。通过后才统计用户数、登录数、今日登录数、聊天消息数和最近 100 条登录记录。

启动初始化管理员也有边界：只有提供管理员邮箱和密码环境变量才运行；邮箱不存在时才新建 ADMIN 用户。若邮箱已经注册，代码不会改密码，也不会把普通用户提升为管理员。这个细节避免把“设置了环境变量”误解成“已有账号会自动变管理员”。

## 重点源码

- [likestorm-front/src/views/Chat.vue](../../likestorm-front/src/views/Chat.vue)
- [src/main/java/com/qc/likestorm/chat/ChatConfiguration.java](../../src/main/java/com/qc/likestorm/chat/ChatConfiguration.java)
- [likestorm-front/src/views/Admin.vue](../../likestorm-front/src/views/Admin.vue)
- [src/main/java/com/qc/likestorm/controller/AdminController.java](../../src/main/java/com/qc/likestorm/controller/AdminController.java)
- [src/main/java/com/qc/likestorm/bootstrap/AdminBootstrap.java](../../src/main/java/com/qc/likestorm/bootstrap/AdminBootstrap.java)
- [src/main/java/com/qc/likestorm/service/LoginLocationService.java](../../src/main/java/com/qc/likestorm/service/LoginLocationService.java)

## 自查

- 为什么隐藏管理面板链接不能代替后端角色校验？
- 当前 WebSocket 消息在哪些情况下不会保存或广播？


## 自查参考

- **答：** 前端隐藏入口只改善界面；客户端可直接请求 API，必须由后端重新校验 Session 用户角色。`n- **答：** 未登录连接会被拒绝；空白或超过 1000 字符的消息会被丢弃，不会保存或广播。


---

[← 第 7 章：点赞方案和缓存取舍](07-design-options.md) | [目录](../README.md) | [第 9 章：配置和本地启动](09-config-run-tests.md) →
