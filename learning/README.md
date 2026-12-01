# LikeStorm 完整源码学习文档

这套文档按真实代码的调用顺序讲解 LikeStorm：从页面和请求入口开始，追到业务服务、Redis、Pulsar、MySQL，再补齐聊天、管理、运行配置和测试。每章都会指出代码入口、主要步骤、数据去向和容易误解的边界。

![LikeStorm 首页完整截图](../readme-assets/home-full-2026-12-01.jpg)

截图覆盖首页主视觉、社区数据、文章卡片、热门排行和页脚。首页内容来自后端；如果本地只显示错误占位，请结合第 10 章检查服务连接。

## 学完后应该能说明

- 浏览器启动后，Vue 如何恢复登录状态并请求博客列表。
- 登录、博客查询、点赞分别经过哪些类和方法。
- 默认点赞为什么先改 Redis，再通过 Pulsar 异步更新 MySQL。
- 消费者怎样合并一批事件，对账任务能修复哪些差异。
- 项目中哪些实现当前会被调用，哪些是对照代码。

## 章节路线

| 章节 | 主题 | 主要源码 |
| --- | --- | --- |
| [第 1 章：项目地图与启动入口](chapters/01-project-map.md) | 模块职责、技术栈、Spring 启动和请求路径 | `ThumbBackendApplication`、`main.js` |
| [第 2 章：前端页面和状态流](chapters/02-frontend.md) | Router、Pinia、Axios、页面数据更新 | `Home.vue`、Store、`request.js` |
| [第 3 章：用户、博客和数据模型](chapters/03-user-and-blog.md) | 注册登录、Session、博客查询、表结构和响应对象 | `UserController`、`BlogServiceImpl`、SQL |
| [第 4 章：一次点赞请求](chapters/04-like-request.md) | Lua 原子操作、服务 Bean 选择和 UI 更新 | `ThumbController`、`ThumbServiceMQImpl` |
| [第 5 章：Pulsar 异步入库](chapters/05-persistence.md) | 事件、批量消费、事务和 SQL 更新 | `ThumbEvent`、`ThumbConsumer` |
| [第 6 章：重试、对账和运行指标](chapters/06-reliability.md) | 发送失败、重投、死信、对账和指标 | `ThumbReconcileJob`、`ThumbConsumerConfig` |
| [第 7 章：点赞方案和缓存取舍](chapters/07-design-options.md) | 三个服务实现、Caffeine、HeavyKeeper | `ThumbService*`、`CacheManager` |
| [第 8 章：对话室和管理面板](chapters/08-chat-admin.md) | WebSocket、管理员统计和登录地点 | `ChatConfiguration`、`AdminController` |
| [第 9 章：配置和本地启动](chapters/09-config-run-tests.md) | 服务依赖、环境变量、数据库初始化和启动顺序 | `application.yml`、`README.md` |
| [第 10 章：测试与故障排查](chapters/10-testing-and-troubleshooting.md) | 测试边界、隔离数据和手工追踪完整链路 | `TESTING.md`、集成测试 |

## 推荐学习路线

| 阶段 | 章节 | 学习目标 |
| --- | --- | --- |
| 先看全貌 | 第 1–2 章 | 搞清前端、后端和页面请求如何连接起来 |
| 读懂业务 | 第 3–4 章 | 追踪用户登录、博客查询和点赞请求 |
| 吃透数据流 | 第 5–7 章 | 看懂异步入库、故障恢复和三种点赞实现的区别 |
| 补齐工程能力 | 第 8–10 章 | 理解聊天、管理、运行配置和测试边界 |

建议每章按「先看流程图 → 找入口方法 → 对照代码片段 → 自己复述数据流 → 做自查题」阅读。重点先读第 4 至第 6 章：这三章串起项目最有代表性的 Redis、Pulsar、MySQL 链路。

## 阅读每章时要抓住什么

阅读一个接口时，依次回答五个问题：请求从哪个页面发出、经过哪个 Controller、Service 做了哪些判断、数据写到哪里、接口返回时哪些动作已经完成。这样可以区分「页面显示成功」「Redis 状态已改」和「MySQL 事务已提交」，避免只记类名。

代码片段只保留理解当前流程所需的部分。遇到 @Resource、@Transactional、@Scheduled 或 @PulsarListener，先看注解如何连接对象或触发方法，再看方法体中的业务步骤。

## 关键调用链索引

| 场景 | 从页面到数据层的路径 |
| --- | --- |
| 恢复登录 | [App.vue](../likestorm-front/src/App.vue) → [user.js](../likestorm-front/src/stores/user.js) 的 restoreLogin → UserController.current → Session |
| 加载博客 | [Home.vue](../likestorm-front/src/views/Home.vue) → [blog.js](../likestorm-front/src/stores/blog.js) 的 fetchBlogs → [services.js](../likestorm-front/src/api/services.js) → BlogController.list → BlogServiceImpl.getBlogVOList |
| 注册与登录 | [Login.vue](../likestorm-front/src/views/Login.vue) → userApi → [UserController.java](../src/main/java/com/qc/likestorm/controller/UserController.java) 的 sendCode / register / login → Redis、MySQL、Session |
| 点赞与取消 | [ThumbButton.vue](../likestorm-front/src/components/ThumbButton.vue) → [thumb.js](../likestorm-front/src/stores/thumb.js) → ThumbController → [ThumbServiceMQImpl.java](../src/main/java/com/qc/likestorm/service/impl/ThumbServiceMQImpl.java) → Redis Lua、Pulsar |
| 异步入库 | [ThumbConsumer.java](../src/main/java/com/qc/likestorm/listener/thumb/ThumbConsumer.java) 的 processBatch → [BlogMapper.xml](../src/main/resources/mapper/BlogMapper.xml) → MySQL |
| 每日对账 | [ThumbReconcileJob.java](../src/main/java/com/qc/likestorm/job/ThumbReconcileJob.java) 的 run → Redis/MySQL 差异 → Pulsar 补偿事件 |

## 整体架构

```mermaid
flowchart LR
    U[浏览器用户] --> F[Vue 3 页面]
    F -->|HTTP /api| C[Spring MVC Controller]
    C --> S[Service]
    S -->|登录与点赞状态| R[(Redis)]
    S -->|博客与用户资料| M[(MySQL)]
    S -->|点赞事件| P[Pulsar thumb-topic]
    P --> K[批量 Consumer]
    K --> M
    F -->|WebSocket /api/ws/chat| W[ChatConfiguration]
    W --> M
    J[每日对账任务] --> R
    J --> P
```

默认点赞路径是：Redis Lua 先改变用户点赞状态，服务随后异步发送事件；消费者再把点赞记录和博客计数写入 MySQL。聊天和常规用户、博客查询不走点赞消息队列。

## 建议阅读顺序

先读第 1 至第 3 章建立前后端和数据模型概念，再连续读第 4 至第 6 章追踪点赞。第 7 章比较实现，第 8 至第 10 章补齐功能、运行方式和验证边界。

启动步骤见根目录 [README.md](../README.md)。执行集成测试前必须先读 [TESTING.md](../TESTING.md)，并确认使用可丢弃的测试数据库和 Redis。
