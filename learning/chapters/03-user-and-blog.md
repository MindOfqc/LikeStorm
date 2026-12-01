# 第 3 章：用户、博客和数据模型

## 本章目标

读懂登录状态是怎样建立的，博客列表为什么包含当前用户的点赞标记，以及响应和数据库对象如何衔接。

![LikeStorm 登录界面](../../readme-assets/login-full-2026-12-01.jpg)

## 1. 注册和登录是一条怎样的流程

```mermaid
sequenceDiagram
    participant F as Login.vue
    participant U as UserController
    participant S as Session
    participant R as Redis
    participant D as MySQL
    F->>U: GET /user/captcha
    U-->>F: 图片和 Session 中的滑块目标
    F->>U: POST /user/captcha
    U-->>F: 一次性验证通过
    F->>U: POST /user/send-code
    U->>R: 保存验证码哈希和冷却时间
    U-->>F: 邮件发送结果
    F->>U: POST /user/register
    U->>D: 保存邮箱、昵称和 BCrypt 密码哈希
F->>U: 登录前单独获取并验证新的滑块
    F->>U: POST /user/login
    U->>S: 更新 Session ID 并保存登录用户
    U->>D: 新增 login_event
```

图中先展示注册流程。登录和发邮件验证码都会各自消耗一次滑块验证；注册完成后再登录时，需要重新获取并通过一次验证，不能复用注册前的标记。

`UserController` 生成一个 SVG 滑块图，将目标位置和生成时间放在 Session。前端提交拖动位置后，后端允许最多 2 像素误差，并要求验证结果不超过 2 分钟。验证通过标记只能使用一次；发送邮件验证码和登录都会消费这次验证。

验证码邮件中的 6 位数字有效 10 分钟。Redis 保存的是验证码哈希而不是原文；注册成功后验证码会被删除，不能重复使用。注册时要求 QQ 邮箱、昵称 1 到 30 个字符、密码至少 8 个字符且 UTF-8 长度不超过 72 字节，密码使用 BCrypt 编码。

## 2. Session 怎样成为登录状态

登录成功后，后端调用 `request.changeSessionId()`，再把 User 存到 Session 的 `LOGIN_USER` 属性。浏览器通过 Cookie 在后续请求中携带会话标识。`App.vue` 启动时调用 `restoreLogin()`，该动作实际请求 `/api/user/get/login` 并还原 Pinia 中的用户状态。

退出会使服务器 Session 失效，再清空前端用户信息。`UserServiceImpl.getLoginUser` 从请求 Session 中读取用户对象，是点赞、聊天和管理接口获取当前用户的共同入口。

## 3. 登录和邮件频率限制

| 操作 | 当前限制 | 保存位置 |
| --- | --- | --- |
| 邮件验证码发送 | 每个来源 IP 每小时最多 20 次；同一邮箱冷却 60 秒 | Redis |
| 验证码猜测 | 10 分钟内最多 8 次 | Redis |
| 登录 | 每个来源 IP 15 分钟最多 50 次；每个账号最多 10 次 | Redis |

登录成功后会清除该邮箱的账号失败计数。内置滑块和频率限制是项目的基础演示措施，不能等同于完整的生产风控。

## 4. MySQL 中有哪些对象

```mermaid
erDiagram
    USER ||--o{ BLOG : writes
    USER ||--o{ THUMB : likes
    BLOG ||--o{ THUMB : receives
    USER ||--o{ LOGIN_EVENT : logs
    USER ||--o{ CHAT_MESSAGE : sends
```

| 表 | 主要字段 | 约束或用途 |
| --- | --- | --- |
| `user` | `id`、`username`、`email`、`passwordHash`、`role` | email 唯一；User 的 `passwordHash` 被 `@JsonIgnore` 排除在 JSON 外 |
| `blog` | `id`、`userId`、标题、封面、内容、`thumbCount`、创建/更新时间 | `userId` 有索引，计数由消费者批量更新 |
| `thumb` | `id`、`userId`、`blogId`、创建时间 | `(userId, blogId)` 唯一，表示一人对一篇文章最多一条点赞记录 |
| `login_event` | 用户、IP、地点和时间 | 管理面板展示登录记录 |
| `chat_message` | 用户、消息内容和时间 | 内容最多 1000 字符，保存对话记录 |

结构定义在 `sql/create_table.sql`。`sql/account_migration.sql` 供已有旧库使用，会增加邮箱、密码哈希、角色字段并创建登录和聊天表；旧账号若没有邮箱和密码，需要走新注册流程。

## 5. Blog、BlogVO、Mapper 的关系

`Blog` 是数据库实体，包含作者 userId、标题、封面、正文、thumbCount、createTime 和 updateTime。`BlogVO` 是返回给页面的对象，包含 id、title、coverImg、content、thumbCount、createTime 和当前用户的 hasThumb；它不返回作者 userId 和 updateTime。`BlogController.list` 先查 Blog 列表，再让 `BlogServiceImpl.getBlogVOList` 组装 VO。

用户已登录时，列表方法会用一次 Redis Hash `multiGet` 查询该用户对列表文章的点赞状态，再将结果写入每个 BlogVO。游客没有当前用户点赞映射。详情方法会查询单篇博客，并通过 `ThumbService.hasThumb` 获取点赞状态。

Mapper 接口继承 MyBatis-Plus 的 `BaseMapper` 以复用 CRUD。`BlogMapper` 另声明 `batchUpdateThumbCount`，对应 `src/main/resources/mapper/BlogMapper.xml` 中的 CASE 批量更新 SQL。

## 6. API 返回格式和错误

普通接口使用 `BaseResponse<T>`，字段是 `code`、`data`、`message`。`ResultUtils.success` 返回 `code = 0`；失败用 `ErrorCode` 的枚举值。`GlobalExceptionHandler` 捕获 `RuntimeException` 并转成 `OPERATION_ERROR` 响应。

例如成功响应的 code 为 0，data 保存业务对象，message 为 ok。Controller 不直接拼 JSON，而是通过 ResultUtils 创建 BaseResponse；前端先检查 code，再读取 data。全局异常处理只覆盖 RuntimeException，不能据此认为所有 Java 异常都会转换成相同响应。

| 方法 | 路径 | 作用 |
| --- | --- | --- |
| GET | `/api/user/captcha` | 生成滑块图 |
| POST | `/api/user/captcha` | 校验滑块位置 |
| POST | `/api/user/send-code` | 发注册邮件验证码 |
| POST | `/api/user/register` | 创建普通用户 |
| POST | `/api/user/login`、`/api/user/logout` | 登录和退出 |
| GET | `/api/user/get/login` | 返回当前 Session 用户 |
| GET | `/api/blog/list`、`/api/blog/get?blogId=...` | 查询列表和详情 |

## 7. 登录代码按执行顺序拆解

登录方法的关键顺序如下：

1. consumeCaptcha 读取并删除 Session 中的一次性验证标记；没有标记或已超时就返回错误。
2. limited 分别检查来源 IP 和邮箱账号的失败次数，超限就停止。
3. 按邮箱从 MySQL 查 User，再用 BCrypt 的 matches 比对输入密码和 passwordHash。
4. 密码正确后调用 changeSessionId，再把 User 放进 Session 的 LOGIN_USER 属性。
5. 插入 login_event，并返回统一的成功响应。

重要的是先消耗验证码和检查频率，再查账号密码；只有密码通过后才更新 Session。changeSessionId 会更换当前会话 ID，减少登录前后继续沿用同一 ID 的风险。Session 是后端登录依据，Pinia 只保存页面展示所需的用户信息，不能代替服务器验证。

注册验证码也有明确的状态变化：Redis 保存 BCrypt 哈希和 10 分钟有效期；用户提交时，后端使用 encoder.matches 比对；比对通过后删除 Redis 验证码，再保存新用户。验证码删除成功后才继续建用户，因此它是一次性的。若邮箱已存在，数据库唯一约束会触发重复键异常并返回“邮箱已注册”。

### UserController.login 的关键分支

下面是登录方法从验证码到写入 Session 的核心片段：

```java
if (!consumeCaptcha(request.getSession())) {
    return ResultUtils.error(ErrorCode.PARAMS_ERROR, "请先完成滑块验证");
}
if (limited("auth:login:ip:" + request.getRemoteAddr(), 50, Duration.ofMinutes(15)) ||
        limited("auth:login:account:" + email, 10, Duration.ofMinutes(15))) {
    return ResultUtils.error(ErrorCode.OPERATION_ERROR, "尝试次数过多，请稍后再试");
}
User user = users.lambdaQuery().eq(User::getEmail, email).one();
if (user == null || user.getPasswordHash() == null ||
        !encoder.matches(password, user.getPasswordHash())) {
    return ResultUtils.error(ErrorCode.PARAMS_ERROR, "账号或密码错误");
}
request.changeSessionId();
request.getSession().setAttribute(UserConstant.LOGIN_USER, user);
```

第一段验证不是从表单重新算密码，而是读取 Session 中刚才验证通过的标记；consumeCaptcha 会立刻删除标记，因此同一次滑块不能再次用于登录。两个 limited 调用分别按 IP 和邮箱计数，Redis key 带有时间有效期。密码比对使用 BCrypt 的 matches，数据库里保存的是编码后的哈希，不是明文。只有这些检查都通过，才把用户对象写进 Session。

## 8. Blog 为什么要转成 BlogVO

数据库实体 Blog 面向存储，包含作者 ID、更新时间等字段；前端不需要全部字段，所以 Service 把它复制成 BlogVO。列表和详情都由 BlogController 调用 Service，但附加点赞状态的方法不同：

| 查询 | 点赞状态来源 | 这样做的原因 |
| --- | --- | --- |
| 博客列表 | 对 Redis 用户 Hash 做一次 multiGet | 一次查询覆盖列表中的多篇文章，避免每篇文章单独访问 Redis |
| 博客详情 | 调用 ThumbService.hasThumb(blogId, userId) | 只需判断当前文章的一条状态 |
| 游客 | 不设置当前用户的点赞标记 | 游客没有可查询的登录用户 ID |

列表组装可以概括为：

```java
List<Object> blogIds = blogs.stream()
    .map(blog -> blog.getId().toString())
    .toList();
List<Object> liked = redis.opsForHash()
    .multiGet(userThumbKey, blogIds);
```

实际代码接着把非空字段映射成 hasThumb=true，再为每篇 Blog 创建 BlogVO。点赞标记来自 Redis 当前状态，而不是从 thumb 表逐篇查出；这和第 4、5 章的异步写入设计是一致的。

## 重点源码

- [src/main/java/com/qc/likestorm/controller/UserController.java](../../src/main/java/com/qc/likestorm/controller/UserController.java)
- [src/main/java/com/qc/likestorm/service/impl/UserServiceImpl.java](../../src/main/java/com/qc/likestorm/service/impl/UserServiceImpl.java)
- [src/main/java/com/qc/likestorm/controller/BlogController.java](../../src/main/java/com/qc/likestorm/controller/BlogController.java)
- [src/main/java/com/qc/likestorm/service/impl/BlogServiceImpl.java](../../src/main/java/com/qc/likestorm/service/impl/BlogServiceImpl.java)
- [src/main/java/com/qc/likestorm/model/entity/](../../src/main/java/com/qc/likestorm/model/entity/)、`model/vo/`、`model/dto/`
- [src/main/java/com/qc/likestorm/common/BaseResponse.java](../../src/main/java/com/qc/likestorm/common/BaseResponse.java)、`ResultUtils.java`、`ErrorCode.java`
- [sql/create_table.sql](../../sql/create_table.sql)、[sql/account_migration.sql](../../sql/account_migration.sql)

## 自查

- 数据库实体 Blog 和接口对象 BlogVO 为什么不完全相同？
- 登录 Cookie、Pinia 的 `currentUser` 和 MySQL 的 User 分别承担什么职责？




## 自查参考

- **答：** Blog 面向数据库，含作者和更新时间；BlogVO 面向页面，只返回显示字段和当前用户点赞标记。`n- **答：** Cookie 携带会话标识，Session 保存服务端登录用户，Pinia 只保存前端显示状态，MySQL 保存长期账号资料。


---

[← 第 2 章：前端页面和状态流](02-frontend.md) | [目录](../README.md) | [第 4 章：一次点赞请求](04-like-request.md) →
