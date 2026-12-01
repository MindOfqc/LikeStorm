# 第 10 章：测试与故障排查

## 本章目标

知道现有测试检查了什么、没有检查什么，并能按数据流定位页面或点赞链路问题。

## 1. 测试 profile 的隔离

`application-test.yml` 使用单独的 `likestorm_test` 数据库、Redis 14 号库和 `likestorm:test` Session 命名空间，并关闭 Pulsar Listener。测试邮箱发送器由 Mock 替代，不会发送真实邮件。

开始后端测试前，必须把 MySQL 与 Redis 指向可丢弃的开发服务；不要连接日常数据库。具体环境变量和建库方式见根目录 `TESTING.md`。

## 2. 两类后端测试各自证明什么

| 测试 | 覆盖内容 | 不能据此推断 |
| --- | --- | --- |
| `ThumbBackendApplicationTests` | 应用上下文、验证码/邮件验证码/注册登录退出、游客响应、管理员权限、旧 userId 登录入口拒绝 | 不代表真实 SMTP 邮件已送达或真实环境部署正常 |
| `LikeFlowIntegrationTest` | 通过 Redis Lua 点赞/取消，并直接调用 Consumer 检查 MySQL 数据 | Pulsar Producer 被 Mock，不验证真实 Broker 投递和重试 |

点赞集成测试需要显式设置 `LIKESTORM_DISPOSABLE_TEST_DATABASE=true`。50,000 用户写入测试还需要显式 JVM 参数 `-Dlikestorm.run-destructive-tests=true`；只允许在一次性数据库上运行。

在确认测试配置指向一次性数据库后，可按 TESTING.md 的方式运行单项集成测试：

```powershell
$env:LIKESTORM_DISPOSABLE_TEST_DATABASE = "true"
.\mvnw.cmd -Dtest=LikeFlowIntegrationTest test
```

前端 package.json 当前没有自动化测试或 lint 脚本。npm run build 只能检查打包，不等于浏览器已连通后端。

## 3. 安全的学习验证顺序

1. 先读 `TESTING.md`，确认测试连接不是个人日常库。
2. 先看后端和前端构建命令；它们不会验证完整业务链路。
3. 如需验证点赞，准备隔离的 MySQL、Redis 和 Pulsar，使用演示博客与测试账号。
4. 在浏览器 Network 面板检查 `/api/blog/list`、`/api/thumb/do` 的响应。
5. 对照 Redis 用户 Hash、Pulsar `thumb-topic` 消息、Consumer 日志和 MySQL 的 `thumb` 行及 `blog.thumbCount`。
6. 再验证取消点赞，并确认 Redis 标记、MySQL 行和计数都恢复。

常用只读 SQL 示例：

```sql
SELECT id, title, thumbCount FROM blog;
SELECT userId, blogId, createTime FROM thumb ORDER BY createTime DESC;
SELECT userId, ip, location, createdAt FROM login_event ORDER BY createdAt DESC LIMIT 20;
```

## 4. 按现象定位

| 现象 | 建议沿着哪条链路检查 |
| --- | --- |
| 首页能打开但没有博客 | `Home.vue` → `blogApi.getList` → `/api/blog/list` → MySQL 是否有 Blog 行 |
| 刷新后登录状态消失 | 浏览器 Cookie → Axios `withCredentials` → Session Redis → `/api/user/get/login` |
| 游客也能打开 `/admin` 路由 | 路由本身只显示页面；真正是否能读数据要看 `/api/admin/overview` 的服务端角色校验 |
| 点赞按钮失败 | `ThumbButton` → `thumbStore` → `ThumbController` → Lua 状态返回值 |
| Redis 有点赞但数据库没记录 | `sendAsync` → Pulsar Broker → Listener 是否启用 → `ThumbConsumer` 重投/死信/对账日志 |
| 点赞状态短暂成功后刷新消失 | 检查 Pulsar 异步发送失败回调是否还原 Redis 标记 |
| 页面显示加载失败 | Vite `/api` 代理、后端 9199 端口、MySQL/Redis/Pulsar 连接状态 |

## 5. 重要验证边界

浏览器截图只能证明页面可以渲染；前后端构建成功只能证明代码能够打包。真实业务需要依赖 MySQL、Redis、Session、Pulsar、邮件配置和有效会话。项目 README 和测试说明分别记录了这些前置条件。

## 6. 集成测试实际走了哪些步骤

LikeFlowIntegrationTest 的验证方式是：通过真实 Redis 脚本完成点赞和取消，使用 Mock 的 Pulsar Producer 截获事件，再把事件交给 Consumer 方法，最后检查 MySQL 中点赞行和博客计数。这样能检查核心业务协作，却跳过 Broker 网络、主题订阅、消息持久化和真实重投。

```mermaid
sequenceDiagram
    participant T as LikeFlowIntegrationTest
    participant R as 隔离 Redis
    participant P as Mock Pulsar Producer
    participant C as ThumbConsumer
    participant D as 隔离 MySQL
    T->>R: 执行点赞 Lua
    T->>P: 捕获 INCR 事件
    T->>C: 直接传入事件
    C->>D: 写 Thumb 行并增加计数
    T->>R: 执行取消点赞 Lua
    T->>P: 捕获 DECR 事件
    T->>C: 直接传入事件
    C->>D: 删除 Thumb 行并减少计数
```

因此，把这项测试称为“点赞业务与数据库消费者的集成检查”比较准确；不能说它验证了真实 Pulsar 端到端投递。是否执行测试也要先看 TESTING.md，因为测试会连接指定的 MySQL 和 Redis。

测试类先把 Producer 字段替换成 Mock：

```java
@MockitoBean
private PulsarTemplate<ThumbEvent> producer;
```

测试方法准备数据后，通过下面代码完成点赞、捕获事件并直接调用 Consumer：

```java
User user = new User();
user.setUsername("like test");
user.setRole("USER");
users.save(user);
db.update("INSERT INTO blog (id, userId, title, content, thumbCount) VALUES (?, ?, ?, ?, ?)",
        99002L, user.getId(), "点赞测试", "测试内容", 0);
MockHttpServletRequest request = new MockHttpServletRequest();
request.getSession().setAttribute(UserConstant.LOGIN_USER, user);
DoThumbRequest payload = new DoThumbRequest();
payload.setBlogId(99002L);

when(producer.sendAsync(eq("thumb-topic"), any(ThumbEvent.class)))
        .thenReturn(CompletableFuture.completedFuture(MessageId.earliest));
ThumbConsumer consumer = new ThumbConsumer(blogs, thumbs);
assertThat(thumbs.doThumb(payload, request)).isTrue();
ArgumentCaptor<ThumbEvent> events = ArgumentCaptor.forClass(ThumbEvent.class);
verify(producer).sendAsync(eq("thumb-topic"), events.capture());
Message<ThumbEvent> message = mock(Message.class);
when(message.getValue()).thenReturn(events.getValue());
consumer.processBatch(List.of(message));
assertThat(db.queryForObject(
        "SELECT thumbCount FROM blog WHERE id = 99002", Integer.class))
        .isEqualTo(1);
```

@MockitoBean 把 Spring 容器里的 PulsarTemplate 替换为 Mock；sendAsync 只返回一个已经完成的假结果。测试再用 ArgumentCaptor 把事件拿出来，构造 Message 传给 Consumer。因此 Redis 和数据库逻辑会真实执行，Broker 的网络与持久化不会执行。

测试方法最后的 finally 会删除创建的用户点赞 Redis key、测试产生的临时 key、thumb 行、blog 行和临时用户。测试不是只检查返回值，而是分别断言 Redis 状态、事件发送次数、数据库点赞行和博客计数。

## 7. 推荐的代码追踪练习

选择一次点赞，从下面的入口逐个打开源码，并在纸上记下每一步的输入与输出：

1. ThumbButton.handleClick：用户点的是点赞还是取消？
2. ThumbStore.doThumb / undoThumb：何时锁住按钮，何时更新页面？
3. ThumbController.doThumb / undoThumb：接口如何转调 Service？
4. ThumbServiceMQImpl：Redis Lua 返回什么值，事件有哪些字段？
5. ThumbConsumer.processBatch：事件如何合并，批次如何变成 SQL 写入？
6. ThumbReconcileJob：如果 Redis 和 MySQL 不一致，它能修复哪一边？

完成后再用同样的方法追踪登录：Login.vue → userApi → UserController → Session → /user/get/login。目标是能用自己的话讲清“每个组件负责什么”，而不只是背出类名。

## 重点文件

- [TESTING.md](../../TESTING.md)
- [src/main/resources/application-test.yml](../../src/main/resources/application-test.yml)
- [src/test/java/com/qc/likestorm/ThumbBackendApplicationTests.java](../../src/test/java/com/qc/likestorm/ThumbBackendApplicationTests.java)
- [src/test/java/com/qc/likestorm/LikeFlowIntegrationTest.java](../../src/test/java/com/qc/likestorm/LikeFlowIntegrationTest.java)
- [src/main/java/com/qc/likestorm/listener/thumb/ThumbConsumer.java](../../src/main/java/com/qc/likestorm/listener/thumb/ThumbConsumer.java)





## 复盘要点

- **要点：** 点赞集成检查使用隔离 Redis/MySQL、Mock Pulsar Producer，并直接调用 Consumer；它没有验证真实 Broker 投递。`n- **要点：** 前端 build 只验证资源能否打包，不证明后端 API、Session 或外部服务已连接。


---

[← 第 9 章：配置和本地启动](09-config-run-tests.md) | [目录](../README.md)
