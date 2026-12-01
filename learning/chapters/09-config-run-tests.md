# 第 9 章：配置和本地启动

## 本章目标

知道本项目启动需要哪些外部服务，各配置文件的用途，以及服务启动顺序。

## 1. 默认服务与端口

| 服务 | 默认地址 | 用途 |
| --- | --- | --- |
| 后端 Spring Boot | `http://localhost:9199` | REST API、WebSocket、Actuator |
| 前端 Vite | 通常 `http://localhost:5173` | 页面和 API/WebSocket 开发代理 |
| MySQL | `127.0.0.1:3306/thumb_db` | 业务数据 |
| Redis | `127.0.0.1:6379`，数据库 15 | Session、验证码、限流和点赞状态 |
| Pulsar | `pulsar://127.0.0.1:6650` | 默认点赞事件 |
| QQ SMTP | `smtp.qq.com:465` | 发送注册验证码 |

本地开发需要 JDK 21、Node.js 18 或更新版本，以及可连接的 MySQL、Redis 和 Pulsar。

## 2. 配置文件如何覆盖

`src/main/resources/application.yml` 是主配置：服务端口为 9199，Spring MVC 前缀为 `/api`，默认 profile 为 `local`。数据库、Redis、Pulsar 和邮件字段通过 `LIKESTORM_*` 环境变量覆盖。

`application-local.example.yml` 是本机模板。复制成 `application-local.yml` 后填写账号密码，这个本地配置应留在机器上，不提交版本库。用户密码和邮件授权码不要写进公共配置或 Git 历史。

| 配置组 | 主要环境变量 |
| --- | --- |
| MySQL | `LIKESTORM_DB_URL`、`LIKESTORM_DB_USER`、`LIKESTORM_DB_PASSWORD` |
| Redis | `LIKESTORM_REDIS_HOST`、`LIKESTORM_REDIS_PORT`、`LIKESTORM_REDIS_DATABASE`、`LIKESTORM_REDIS_PASSWORD`、`LIKESTORM_REDIS_TIMEOUT` |
| Pulsar | `LIKESTORM_PULSAR_SERVICE_URL`、`LIKESTORM_PULSAR_LISTENERS_ENABLED` |
| 邮件 | `LIKESTORM_MAIL_HOST`、`LIKESTORM_MAIL_PORT`、`LIKESTORM_MAIL_USER`、`LIKESTORM_MAIL_PASSWORD` |
| 初始管理员 | `LIKESTORM_ADMIN_EMAIL`、`LIKESTORM_ADMIN_PASSWORD` |

## 3. 建库和迁移

新库执行 `sql/create_table.sql`。该脚本创建 user、blog、thumb、login_event 和 chat_message 表。已有旧库先备份，再执行 `sql/account_migration.sql` 添加账号相关字段和新表。需要展示博客列表时，还要插入或导入博客数据。

当前根 README 使用 `sql/seed_demo_data.sql` 填充本地演示内容。脚本事务内创建标记为 `likestorm-demo-*` 的演示用户、5 篇文章及示例点赞，并按点赞记录重算这 5 篇文章的 `thumbCount`；演示用户没有邮箱或密码，不能登录。脚本可重复执行，不会删除已有业务记录。

## 4. 启动步骤

1. 启动 MySQL、Redis 和 Pulsar，并确认数据库已创建。
2. 配置本机数据库、Redis、Pulsar 和邮件连接。
3. 在项目根目录执行 `.\mvnw.cmd spring-boot:run` 启动后端。
4. 在 `likestorm-front/` 执行 `npm ci` 安装锁定依赖。
5. 继续在前端目录执行 `npm run dev`，打开 Vite 打印的地址。

Vite 配置把 `/api` 转发给 9199 端口，并启用 WebSocket 代理。只启动前端可以显示静态页面，但无法完成后端查询、Session、邮件或点赞流程。

## 5. 依赖关系示意

```mermaid
flowchart TD
    DB[先准备 MySQL 数据库和演示博客]
    REDIS[准备 Redis]
    PULSAR[准备 Pulsar]
    CONFIG[填写 application-local.yml 或环境变量]
    BACK[启动 Spring Boot]
    FRONT[启动 Vite]
    DB --> BACK
    REDIS --> BACK
    PULSAR --> BACK
    CONFIG --> BACK
    BACK --> FRONT
```

## 6. 配置文件按什么顺序生效

本项目默认 profile 是 local，所以 Spring 读取主 application.yml 后，还会读取 application-local.yml（如果存在）并让 profile 配置覆盖主配置。仓库里的 application-local.example.yml 是模板文件，文件名不符合自动加载规则；需要由本机复制成 application-local.yml，再填写自己的连接信息。

环境变量可覆盖配置中的默认值。例如：

| 变量 | 覆盖内容 |
| --- | --- |
| LIKESTORM_DB_URL、LIKESTORM_DB_USER、LIKESTORM_DB_PASSWORD | MySQL 地址和账号 |
| LIKESTORM_REDIS_HOST、LIKESTORM_REDIS_PORT、LIKESTORM_REDIS_DATABASE、LIKESTORM_REDIS_PASSWORD | Redis 地址、逻辑库和密码 |
| LIKESTORM_PULSAR_SERVICE_URL | Pulsar Broker 地址 |
| LIKESTORM_PULSAR_LISTENERS_ENABLED | 是否启动 Pulsar 监听器 |
| LIKESTORM_MAIL_USER、LIKESTORM_MAIL_PASSWORD | 发信邮箱和授权码 |

主配置中的关键写法如下：

```yaml
spring:
  mvc:
    servlet:
      path: /api
  profiles:
    default: local
  datasource:
    url: ${LIKESTORM_DB_URL:jdbc:mysql://127.0.0.1:3306/thumb_db?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai}
server:
  port: 9199
```

${ENV:默认值} 的意思是优先读环境变量，没有设置时才使用冒号后的默认值。profile default: local 会让本地覆盖文件参与配置；本机模板本身不会自动加载。

application.yml 把 Spring MVC servlet 路径设为 /api、后端端口设为 9199。它没有自动创建业务表；新库仍要按 README 手工执行建表脚本。把数据源配通只代表应用能连接数据库，不代表数据库里已有博客内容。

## 7. 启动后用什么顺序定位问题

```mermaid
flowchart TD
    A[MySQL 能连接且表已创建] --> B[Redis 能连接]
    B --> C[Pulsar 能连接]
    C --> D[后端启动并监听 9199]
    D --> E[前端 Vite 启动]
    E --> F[Network 检查 /api 请求]
    F --> G[查看响应与服务日志]
```

如果首页能打开但文章列表失败，说明浏览器和 Vite 页面至少已启动；此时按 Network 请求确认代理、后端地址和响应码，再查 MySQL 是否有博客数据。不要从“页面能打开”推断业务服务已经连通。

## 重点源码

- [application.yml](../../src/main/resources/application.yml)：端口、/api 前缀、数据库、Redis、Pulsar 和指标配置。
- [application-local.example.yml](../../src/main/resources/application-local.example.yml)：本机服务连接模板。
- [vite.config.js](../../likestorm-front/vite.config.js)：前端开发服务器和 API/WebSocket 代理。
- [create_table.sql](../../sql/create_table.sql)：新数据库表结构。
- [seed_demo_data.sql](../../sql/seed_demo_data.sql)：可重复执行的本地演示数据。
- [README.md](../../README.md)：环境准备和启动命令。

完整命令和示例数据以根目录 README.md 为准。




## 复盘要点

- **要点：** application-local.example.yml 是模板，复制为 application-local.yml 后才会由 local profile 加载。`n- **要点：** 建表脚本创建表，演示脚本填博客；只有表而没有博客时列表仍为空。


---

[← 第 8 章：对话室和管理面板](08-chat-admin.md) | [目录](../README.md) | [第 10 章：测试与故障排查](10-testing-and-troubleshooting.md) →
